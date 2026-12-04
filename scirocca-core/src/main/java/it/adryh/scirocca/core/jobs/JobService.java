package it.adryh.scirocca.core.jobs;

import it.adryh.scirocca.api.bank.Money;
import it.adryh.scirocca.api.text.Theme;
import it.adryh.scirocca.core.city.CitySettings;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

/** Lavori dei cittadini connessi e chi è in servizio. Solo thread principale. */
public final class JobService {

    public static final String CITIZEN = "cittadino";
    public static final String MEDIC = "guaritore";
    public static final String BANKER = "cancelliere";
    public static final String MAYOR = "re";

    private static final Pattern COLOR = Pattern.compile("#[0-9A-Fa-f]{6}");

    private final Map<String, Job> jobs = new LinkedHashMap<>();
    private final Map<UUID, String> assigned = new HashMap<>();
    private final Set<UUID> onDuty = new HashSet<>();

    public JobService(CitySettings settings) {
        ConfigurationSection section = settings.raw().getConfigurationSection("lavori");
        if (section != null) {
            for (String id : section.getKeys(false)) {
                String path = "lavori." + id + ".";
                String color = settings.text(path + "colore");
                jobs.put(id, new Job(id,
                        settings.raw().getString(path + "nome", id),
                        COLOR.matcher(color).matches() ? color : "#F2E3C6",
                        settings.raw().getString(path + "sigla", ""),
                        settings.raw().getString(path + "icona", "ruolo_" + id),
                        Money.parse(settings.raw().getString(path + "stipendio", "0")).orElse(0),
                        settings.raw().getStringList(path + "dotazione"),
                        settings.raw().getBoolean(path + "chiamate", false),
                        settings.raw().getStringList(path + "nomina"),
                        settings.raw().getBoolean(path + "polizia", false),
                        settings.raw().getBoolean(path + "libero", false)));
            }
        }
        jobs.putIfAbsent(CITIZEN, new Job(CITIZEN, "Plebeo", "#7A6A55", "", "ruolo_cittadino",
                0, List.of(), false, List.of(), false, false));
        // Nelle liste i rank vanno per importanza: il plebeo, il piu' basso, sta in fondo.
        Job citizen = jobs.remove(CITIZEN);
        jobs.put(CITIZEN, citizen);
    }

    public Map<String, Job> all() {
        return jobs;
    }

    public Job citizen() {
        return jobs.get(CITIZEN);
    }

    /** Lavoro attuale; cittadino se non ancora caricato o se il lavoro non esiste più. */
    public Job of(UUID uuid) {
        return jobs.getOrDefault(assigned.getOrDefault(uuid, CITIZEN), citizen());
    }

    void assign(UUID uuid, String job) {
        assigned.put(uuid, JobIds.normalize(job));
        onDuty.remove(uuid);
    }

    void forget(UUID uuid) {
        assigned.remove(uuid);
        onDuty.remove(uuid);
    }

    void setDuty(UUID uuid, boolean duty) {
        if (duty) {
            onDuty.add(uuid);
        } else {
            onDuty.remove(uuid);
        }
    }

    void clear() {
        assigned.clear();
        onDuty.clear();
    }

    public boolean isOnDuty(UUID uuid) {
        return onDuty.contains(uuid);
    }

    public boolean isOnDuty(Player player, String job) {
        return onDuty.contains(player.getUniqueId()) && of(player.getUniqueId()).id().equals(job);
    }

    public List<Player> onDuty(String job) {
        return Bukkit.getOnlinePlayers().stream()
                .filter(player -> isOnDuty(player, job))
                .map(Player.class::cast)
                .toList();
    }

    /** Vero se è in servizio in un corpo di polizia. */
    public boolean isPoliceOnDuty(Player player) {
        return isOnDuty(player.getUniqueId()) && of(player.getUniqueId()).police();
    }

    /** Tutti gli agenti in servizio, di qualunque corpo. */
    public List<Player> policeOnDuty() {
        return Bukkit.getOnlinePlayers().stream()
                .filter(this::isPoliceOnDuty)
                .map(Player.class::cast)
                .toList();
    }

    /** La targhetta del ruolo; senza resource pack, o per un lavoro senza targhetta, la sigla colorata. */
    public static Component badge(Theme theme, Job job) {
        return theme.icon(job.icon()).orElseGet(() -> job.tag().isEmpty()
                ? Component.empty()
                : theme.render("<" + job.color() + ">[<tag>] ", Placeholder.unparsed("tag", job.tag())));
    }

}
