package it.adryh.scirocca.economy;

import it.adryh.scirocca.api.text.SmallCapsText;
import it.adryh.scirocca.api.SciroccaApi;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

/** Plugin esterno di esempio: registra il suo modulo nel Core e usa solo l'API. */
public final class EconomyPlugin extends JavaPlugin {

    private SciroccaApi api;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        api = getServer().getServicesManager().load(SciroccaApi.class);
        if (api == null) {
            getLogger().severe("SciroccaCore non disponibile: Economy si disattiva.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        api.modules().register(new MarketModule(this, api));
    }

    @Override
    public void onDisable() {
        if (api != null) {
            api.modules().unregister(MarketModule.ID);
        }
    }

    /** Risposta ai comandi finché il modulo non è attivo. */
    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, String @NotNull [] args) {
        if (api != null) {
            sender.sendMessage(SmallCapsText.of(api.theme().render(
                    "<warm>Il mercato è in avvio o disattivato. Riprova tra poco.</warm>")));
        }
        return true;
    }
}
