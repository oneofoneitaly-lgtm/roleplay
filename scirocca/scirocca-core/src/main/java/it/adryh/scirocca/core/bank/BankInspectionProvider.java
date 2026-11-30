package it.adryh.scirocca.core.bank;

import it.adryh.scirocca.api.bank.AccountId;
import it.adryh.scirocca.api.bank.Money;
import it.adryh.scirocca.api.bank.TransactionType;
import it.adryh.scirocca.api.bank.TransferRequest;
import it.adryh.scirocca.api.interaction.InspectionCard;
import it.adryh.scirocca.api.interaction.InspectionProvider;
import it.adryh.scirocca.api.interaction.InspectionTarget;
import it.adryh.scirocca.api.interaction.InteractionService;
import it.adryh.scirocca.api.interaction.MenuContext;
import it.adryh.scirocca.core.text.Messages;
import java.util.List;
import java.util.OptionalLong;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Aggiunge "Paga" sui giocatori e trasforma il blocco configurato in uno sportello bancario. */
final class BankInspectionProvider implements InspectionProvider {

    private static final int MAX_QUICK_AMOUNTS = InspectionCard.MAX_ACTIONS - 1;

    private final JavaPlugin plugin;
    private final BankActions actions;
    private final Messages messages;
    private final InteractionService interactions;

    BankInspectionProvider(JavaPlugin plugin, BankActions actions, Messages messages,
                           InteractionService interactions) {
        this.plugin = plugin;
        this.actions = actions;
        this.messages = messages;
        this.interactions = interactions;
    }

    @Override
    public void contribute(Player viewer, InspectionTarget target, InspectionCard.Builder card) {
        if (target instanceof InspectionTarget.OfEntity(var entity)
                && entity instanceof Player recipient
                && !recipient.equals(viewer)) {
            card.action(messages.get("menu-pay"), menu -> showAmounts(menu, recipient));
        } else if (target instanceof InspectionTarget.OfBlock(var block)
                && block.getType() == terminalMaterial()) {
            card.title(messages.get("terminal-title"))
                    .line(messages.get("terminal-subtitle"))
                    .action(messages.get("menu-balance"), this::showBalance)
                    .action(messages.get("menu-history"), this::showHistory);
        }
    }

    private void showAmounts(MenuContext menu, Player recipient) {
        InspectionCard.Builder card = InspectionCard.builder()
                .title(messages.get("pay-title", Placeholder.unparsed("player", recipient.getName())))
                .line(messages.get("pay-choose"));
        plugin.getConfig().getStringList("bank.quick-amounts").stream()
                .map(Money::parse)
                .filter(amount -> amount.isPresent() && amount.getAsLong() > 0)
                .mapToLong(OptionalLong::getAsLong)
                .limit(MAX_QUICK_AMOUNTS)
                .forEach(cents -> card.action(
                        messages.get("menu-amount", Placeholder.unparsed("amount", Money.format(cents))),
                        context -> showConfirmation(context, recipient, cents)));
        card.action(messages.get("menu-back"), this::reopen);
        menu.show(card.build());
    }

    private void showConfirmation(MenuContext menu, Player recipient, long cents) {
        // La richiesta nasce qui: due click su "Conferma" riusano lo stesso id e pagano una volta.
        TransferRequest request = TransferRequest.of(
                AccountId.player(menu.viewer().getUniqueId()),
                AccountId.player(recipient.getUniqueId()),
                cents, TransactionType.PAYMENT, "Pagamento di persona");

        menu.show(InspectionCard.builder()
                .title(messages.get("confirm-title"))
                .line(messages.get("confirm-amount", Placeholder.unparsed("amount", Money.format(cents))))
                .line(messages.get("confirm-recipient", Placeholder.unparsed("player", recipient.getName())))
                .action(messages.get("menu-confirm"), context -> {
                    Player viewer = context.viewer();
                    context.close();
                    if (!isNearby(viewer, recipient)) {
                        messages.send(viewer, "player-too-far");
                        return;
                    }
                    actions.pay(viewer, request, recipient.getName());
                })
                .action(messages.get("menu-back"), context -> showAmounts(context, recipient))
                .build());
    }

    private void showBalance(MenuContext menu) {
        menu.show(loading());
        actions.balance(menu.viewer(), account -> menu.show(InspectionCard.builder()
                .title(messages.get("terminal-title"))
                .line(messages.get("terminal-balance",
                        Placeholder.unparsed("balance", Money.format(account.balanceCents()))))
                .action(messages.get("menu-back"), this::reopen)
                .build()));
    }

    private void showHistory(MenuContext menu) {
        menu.show(loading());
        actions.history(menu.viewer(), lines -> {
            List<Component> content = lines.isEmpty() ? List.of(messages.get("bank-history-empty")) : lines;
            InspectionCard.Builder card = InspectionCard.builder().title(messages.get("terminal-title"));
            content.forEach(card::line);
            menu.show(card.action(messages.get("menu-back"), this::reopen).build());
        });
    }

    private InspectionCard loading() {
        return InspectionCard.builder().title(messages.get("loading")).build();
    }

    private void reopen(MenuContext menu) {
        Player viewer = menu.viewer();
        InspectionTarget target = menu.target();
        menu.close();
        interactions.open(viewer, target);
    }

    private boolean isNearby(Player viewer, Player other) {
        double range = plugin.getConfig().getDouble("interaction.max-target-distance", 6.0);
        return other.isOnline()
                && other.getWorld().equals(viewer.getWorld())
                && other.getLocation().distanceSquared(viewer.getLocation()) <= range * range;
    }

    private Material terminalMaterial() {
        Material material = Material.matchMaterial(
                plugin.getConfig().getString("bank.terminal-block", "LODESTONE"));
        return material == null ? Material.LODESTONE : material;
    }
}
