package it.adryh.scirocca.economy;

import it.adryh.scirocca.api.text.SmallCapsText;
import it.adryh.scirocca.api.SciroccaApi;
import it.adryh.scirocca.api.bank.AccountId;
import it.adryh.scirocca.api.bank.Money;
import it.adryh.scirocca.api.bank.TransactionType;
import it.adryh.scirocca.api.bank.TransferRequest;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

final class MarketCommands implements CommandExecutor {

    private final JavaPlugin plugin;
    private final SciroccaApi api;
    private final MarketBoard board;

    MarketCommands(JavaPlugin plugin, SciroccaApi api, MarketBoard board) {
        this.plugin = plugin;
        this.api = api;
        this.board = board;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, String @NotNull [] args) {
        if (command.getName().equalsIgnoreCase("mercato")) {
            showBoard(sender);
        } else if (sender instanceof Player player) {
            sellHeldStack(player);
        } else {
            send(sender, "<err>Comando riservato ai giocatori.</err>");
        }
        return true;
    }

    private void showBoard(CommandSender sender) {
        send(sender, "<icon:market><bold><accent>Borsa Viva</accent></bold> <muted>prezzo per unità</muted>");
        board.listings().forEach((material, listing) -> {
            double multiplier = board.multiplier(material);
            long change = Math.round((multiplier - 1) * 100);
            send(sender, "<text><item></text> <warm><price></warm> "
                            + (change < 0 ? "<err>▼ <change>%</err>" : "<ok>● stabile</ok>"),
                    Placeholder.component("item", Component.translatable(material.translationKey())),
                    Placeholder.unparsed("price",
                            Money.format(PriceCurve.unitPrice(listing.baseCents(), multiplier))),
                    Placeholder.unparsed("change", Long.toString(change)));
        });
    }

    private void sellHeldStack(Player player) {
        if (player.getGameMode() != GameMode.SURVIVAL && player.getGameMode() != GameMode.ADVENTURE) {
            send(player, "<err>Non puoi vendere in questa modalità di gioco.</err>");
            return;
        }
        ItemStack held = player.getInventory().getItemInMainHand();
        Material material = held.getType();
        // Oggetti rinominati o modificati sono esclusi: potrebbero essere pezzi unici.
        if (material.isAir() || !board.listings().containsKey(material) || held.hasItemMeta()) {
            send(player, "<err>La Borsa non compra l'oggetto che hai in mano.</err> <muted>/mercato</muted>");
            return;
        }
        ItemStack sold = held.clone();
        int amount = sold.getAmount();
        double before = board.multiplier(material);
        PriceCurve.Quote quote = board.quote(material, amount);
        if (quote.totalCents() <= 0) {
            send(player, "<err>Il valore è troppo basso per essere liquidato.</err>");
            return;
        }

        // Prima si ritira la merce, poi si paga: così non può essere venduta due volte.
        player.getInventory().setItemInMainHand(null);
        double impact = quote.multiplierAfter() - before;
        board.shift(material, impact);

        TransferRequest payment = TransferRequest.of(AccountId.TREASURY,
                AccountId.player(player.getUniqueId()), quote.totalCents(),
                TransactionType.MARKET_SALE, "Vendita " + amount + "x " + material.name());

        api.bank().transfer(payment).whenCompleteAsync((result, error) -> {
            if (error == null && result.successful()) {
                send(player, "<text>Venduti <amount> pezzi per</text> <ok><total></ok>",
                        Placeholder.unparsed("amount", Integer.toString(amount)),
                        Placeholder.unparsed("total", Money.format(quote.totalCents())));
                return;
            }
            if (error != null) {
                plugin.getLogger().log(Level.SEVERE, "Pagamento di mercato fallito", error);
            }
            board.shift(material, -impact);
            refund(player, sold);
        }, api.mainThread());
    }

    private void refund(Player player, ItemStack items) {
        if (!player.isOnline()) {
            plugin.getLogger().severe("RIMBORSO MANUALE per " + player.getName() + " ("
                    + player.getUniqueId() + "): " + items.getAmount() + "x " + items.getType());
            return;
        }
        player.getInventory().addItem(items).values()
                .forEach(left -> player.getWorld().dropItemNaturally(player.getLocation(), left));
        send(player, "<err>Vendita annullata: la merce ti è stata restituita.</err>");
    }

    private void send(CommandSender receiver, String template,
                      net.kyori.adventure.text.minimessage.tag.resolver.TagResolver... placeholders) {
        receiver.sendMessage(SmallCapsText.of(api.theme().render(template, placeholders)));
    }
}
