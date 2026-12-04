package it.adryh.scirocca.core.extras;

import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.api.text.SmallCapsText;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.city.CitySettings;
import it.adryh.scirocca.core.vip.VipModule;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

/**
 * Cose di contorno: messaggi d'entrata e di uscita curati (al posto di quelli gialli), messaggi automatici in chat
 * a intervalli e niente advancement (ne' messaggi ne' riquadri). Testi e link in annunci.yml.
 */
public final class ExtrasModule implements SciroccaModule, Listener {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final City city;
    private final VipModule vips;
    private BukkitTask task;
    private int last = -1;

    public ExtrasModule(City city, VipModule vips) {
        this.city = city;
        this.vips = vips;
    }

    @Override
    public String id() {
        return "extra";
    }

    @Override
    public void enable() {
        Bukkit.getPluginManager().registerEvents(this, city.plugin());
        YamlConfiguration settings = CitySettings.load(city.plugin(), "annunci.yml").raw();
        if (settings.getBoolean("automatici.attivi")) {
            long period = Math.max(1, settings.getInt("automatici.intervallo-minuti")) * 60L * 20L;
            task = Bukkit.getScheduler().runTaskTimer(city.plugin(), this::announce, period, period);
        }
    }

    @Override
    public void disable() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        HandlerList.unregisterAll(this);
    }

    private YamlConfiguration settings() {
        return CitySettings.load(city.plugin(), "annunci.yml").raw();
    }

    // ---- entrata e uscita ----

    @EventHandler(priority = EventPriority.HIGH)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        YamlConfiguration settings = settings();
        String format = settings.getString("entrata.normale");
        TagResolver tier = TagResolver.empty();
        var vip = vips.tierOf(player);
        if (!player.hasPlayedBefore()) {
            format = settings.getString("entrata.prima-volta");
        } else if (vip.isPresent()) {
            format = settings.getString("entrata.vip");
        }
        if (vip.isPresent()) {
            tier = TagResolver.resolver(
                    Placeholder.parsed("c", "<" + vip.get().color() + ">"),
                    Placeholder.unparsed("tier", vip.get().name()));
        }
        event.joinMessage(render(format, player, tier));
        vip.ifPresent(t -> Bukkit.getScheduler().runTaskLater(city.plugin(), () -> flourish(player, t), 20L));
    }

    /** L'effetto d'entrata dei VIP: polvere colorata col colore del grado, piu' ricca ai gradi alti. */
    private void flourish(Player player, VipModule.Tier tier) {
        if (!player.isOnline()) {
            return;
        }
        int rank = vips.tiers().indexOf(tier);
        org.bukkit.Location at = player.getLocation().add(0, 1, 0);
        org.bukkit.Color color = org.bukkit.Color.fromRGB(Integer.parseInt(tier.color().substring(1), 16));
        player.getWorld().spawnParticle(org.bukkit.Particle.DUST, at, 30 + rank * 10, 0.5, 0.9, 0.5,
                new org.bukkit.Particle.DustOptions(color, 1.6f));
        if (rank >= 3) {
            player.getWorld().spawnParticle(org.bukkit.Particle.END_ROD, at, 10 + rank * 3, 0.4, 0.8, 0.4, 0.02);
        }
        player.getWorld().playSound(at, org.bukkit.Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 1.4f);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onQuit(PlayerQuitEvent event) {
        event.quitMessage(render(settings().getString("uscita.normale"), event.getPlayer(), TagResolver.empty()));
    }

    private Component render(String format, Player player, TagResolver extra) {
        if (format == null || format.isBlank()) {
            return null;
        }
        return SmallCapsText.of(MM.deserialize(format, Placeholder.unparsed("player", player.getName()), extra));
    }

    // ---- messaggi automatici ----

    private void announce() {
        if (Bukkit.getOnlinePlayers().isEmpty()) {
            return;
        }
        YamlConfiguration settings = settings();
        List<Component> options = new ArrayList<>();
        for (Map<?, ?> entry : settings.getMapList("automatici.messaggi")) {
            Object text = entry.get("testo");
            if (text == null) {
                continue;
            }
            Component line = SmallCapsText.of(MM.deserialize(String.valueOf(text)));
            Object linkName = entry.get("link");
            if (linkName != null) {
                String link = settings.getString("automatici.link." + linkName);
                if (link == null || link.isBlank()) {
                    continue; // senza il link vero il messaggio non ha senso
                }
                line = line.append(Component.text(" ")).append(link(link.trim()));
            }
            options.add(line);
        }
        if (options.isEmpty()) {
            return;
        }
        int index = ThreadLocalRandom.current().nextInt(options.size());
        if (options.size() > 1 && index == last) {
            index = (index + 1) % options.size();
        }
        last = index;
        String prefix = settings.getString("automatici.prefisso");
        Component message = Component.empty()
                .append(SmallCapsText.of(MM.deserialize(prefix == null ? "" : prefix)))
                .append(options.get(index));
        Bukkit.getOnlinePlayers().forEach(player -> player.sendMessage(message));
    }

    private static Component link(String address) {
        String url = address.startsWith("http") ? address : "https://" + address;
        return Component.text(address.replaceFirst("^https?://", ""), NamedTextColor.AQUA)
                .decorate(TextDecoration.UNDERLINED)
                .clickEvent(ClickEvent.openUrl(url));
    }

    // ---- advancement ----

    /** Niente messaggio in chat e l'advancement viene subito ritirato (il riquadro puo' comparire un attimo). */
    @EventHandler
    public void onAdvancement(org.bukkit.event.player.PlayerAdvancementDoneEvent event) {
        event.message(null);
        org.bukkit.advancement.Advancement advancement = event.getAdvancement();
        if (advancement.getKey().getKey().startsWith("recipes/")) {
            return;
        }
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(city.plugin(), () -> {
            var progress = player.getAdvancementProgress(advancement);
            for (String criterion : new ArrayList<>(progress.getAwardedCriteria())) {
                progress.revokeCriteria(criterion);
            }
        });
    }
}
