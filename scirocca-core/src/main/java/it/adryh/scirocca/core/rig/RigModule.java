package it.adryh.scirocca.core.rig;

import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.core.city.City;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Modelli 3D animati fatti a pezzi: ogni pezzo e' un ItemDisplay col suo modello del resource pack, ruotato attorno
 * a un perno (gambe, collo, coda, mantello). I pezzi seguono un proprietario (un cavallo o un giocatore) e vengono
 * riposizionati ogni tick. Modelli, texture e perni sono generati da tools/rig3d.py (perni in rig3d.yml).
 *
 * <p>Non e' mai stato provato in gioco: se i pezzi compaiono girati, {@code rig.rotazione-gradi} in citta.yml
 * aggiunge una rotazione fissa.
 */
public final class RigModule implements SciroccaModule {

    /** Dove si aggancia il modello e come si muove. */
    public enum Kind { HORSE, HEAD, BACK }

    private static final class Piece {
        final ItemDisplay display;
        final String part;
        final Vector3f pivot;
        float lastX = Float.NaN;
        float lastZ = Float.NaN;
        float lastLift = Float.NaN;
        float lastOffset = Float.NaN;

        Piece(ItemDisplay display, String part, Vector3f pivot) {
            this.display = display;
            this.part = part;
            this.pivot = pivot;
        }
    }

    private static final class Rig {
        final Entity owner;
        final Kind kind;
        final List<Piece> pieces = new ArrayList<>();
        Location last;
        double phase;
        double speed;

        Rig(Entity owner, Kind kind) {
            this.owner = owner;
            this.kind = kind;
        }
    }

    private final City city;
    private final Map<String, Rig> rigs = new HashMap<>();
    private final Map<String, Map<String, Vector3f>> pivots = new HashMap<>();
    private BukkitTask task;
    private long tick;
    private float extraYaw;
    private double headHeight = 1.75;
    private double shoulderHeight = 1.5;

    public RigModule(City city) {
        this.city = city;
    }

    @Override
    public String id() {
        return "rig";
    }

    @Override
    public void enable() {
        loadPivots();
        var raw = city.settings().raw();
        extraYaw = (float) raw.getDouble("rig.rotazione-gradi");
        if (raw.contains("rig.altezza-testa")) {
            headHeight = raw.getDouble("rig.altezza-testa");
        }
        if (raw.contains("rig.altezza-spalle")) {
            shoulderHeight = raw.getDouble("rig.altezza-spalle");
        }
        task = Bukkit.getScheduler().runTaskTimer(city.plugin(), this::tick, 1L, 1L);
    }

    @Override
    public void disable() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        for (Rig rig : new ArrayList<>(rigs.values())) {
            remove(rig);
        }
        rigs.clear();
    }

    private void loadPivots() {
        pivots.clear();
        var in = city.plugin().getResource("rig3d.yml");
        if (in == null) {
            city.plugin().getLogger().warning("rig3d.yml non trovato: niente modelli 3D.");
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        for (String rigId : yaml.getKeys(false)) {
            var section = yaml.getConfigurationSection(rigId);
            if (section == null) {
                continue;
            }
            Map<String, Vector3f> parts = new java.util.LinkedHashMap<>();
            for (String part : section.getKeys(false)) {
                List<Double> v = section.getDoubleList(part);
                if (v.size() == 3) {
                    parts.put(part, new Vector3f(v.get(0).floatValue(), v.get(1).floatValue(), v.get(2).floatValue()));
                }
            }
            pivots.put(rigId, parts);
        }
    }

    /** I nomi dei pezzi di un modello (per le icone dei menu). */
    public List<String> parts(String rigId) {
        Map<String, Vector3f> parts = pivots.get(rigId);
        return parts == null ? List.of() : new ArrayList<>(parts.keySet());
    }

    /** Un oggetto che mostra il modello di un pezzo, per le icone nei menu. */
    public static ItemStack icon(String model) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setItemModel(new NamespacedKey("scirocca", "rig/" + model));
        item.setItemMeta(meta);
        return item;
    }

    private static String key(Entity owner, Kind kind) {
        return owner.getUniqueId() + ":" + kind;
    }

    /** Mostra un modello addosso a un proprietario. Sostituisce quello dello stesso tipo. */
    public boolean attach(Entity owner, Kind kind, String rigId, String skin) {
        detach(owner.getUniqueId(), kind);
        Map<String, Vector3f> parts = pivots.get(rigId);
        if (parts == null || parts.isEmpty()) {
            return false;
        }
        Rig rig = new Rig(owner, kind);
        Location base = anchor(rig);
        for (Map.Entry<String, Vector3f> e : parts.entrySet()) {
            ItemStack item = icon(rigId + "_" + skin + "_" + e.getKey());
            ItemDisplay display = base.getWorld().spawn(base, ItemDisplay.class, d -> {
                d.setItemStack(item);
                d.setPersistent(false);
                d.setTeleportDuration(1);
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(2);
                d.setViewRange(2.0f);
                d.setBillboard(Display.Billboard.FIXED);
            });
            Piece piece = new Piece(display, e.getKey(), e.getValue());
            rig.pieces.add(piece);
            if (rig.kind != Kind.HORSE && owner instanceof Player player) {
                player.addPassenger(display);
            }
            place(rig, piece, 0f, 0f, 0f);
        }
        rig.last = owner.getLocation();
        rigs.put(key(owner, kind), rig);
        return true;
    }

    public void detach(UUID owner, Kind kind) {
        Rig rig = rigs.remove(owner + ":" + kind);
        if (rig != null) {
            remove(rig);
        }
    }

    public void detachAll(UUID owner) {
        for (Kind kind : Kind.values()) {
            detach(owner, kind);
        }
    }

    private void remove(Rig rig) {
        for (Piece piece : rig.pieces) {
            if (piece.display.isValid()) {
                piece.display.remove();
            }
        }
        rig.pieces.clear();
    }

    // ---- ogni tick ----

    private void tick() {
        tick++;
        for (var it = rigs.entrySet().iterator(); it.hasNext(); ) {
            Rig rig = it.next().getValue();
            Entity owner = rig.owner;
            boolean gone = !owner.isValid() || owner.isDead() || (owner instanceof Player p && !p.isOnline());
            if (gone) {
                remove(rig);
                it.remove();
                continue;
            }
            try {
                update(rig);
            } catch (RuntimeException exception) {
                city.plugin().getLogger().warning("Modello 3D rimosso per errore: " + exception);
                remove(rig);
                it.remove();
            }
        }
    }

    private void update(Rig rig) {
        Location now = rig.owner.getLocation();
        double moved = 0;
        if (rig.last != null && rig.last.getWorld() == now.getWorld()) {
            moved = Math.hypot(now.getX() - rig.last.getX(), now.getZ() - rig.last.getZ());
        }
        rig.last = now;
        double target = Math.min(1.0, moved / (rig.kind == Kind.HORSE ? 0.35 : 0.25));
        rig.speed += (target - rig.speed) * 0.35;
        rig.phase += moved * 3.2;
        double s = rig.speed;
        double p = rig.phase;
        for (Piece piece : rig.pieces) {
            float rx = 0, rz = 0, lift = 0;
            if (rig.kind == Kind.HORSE) {
                double amp = 36.0 * s;
                switch (piece.part) {
                    case "gamba_sd", "gamba_ps" -> rx = (float) (amp * Math.sin(p));
                    case "gamba_pd", "gamba_ss" -> rx = (float) (amp * Math.sin(p + Math.PI));
                    case "testa" -> rx = (float) (4.0 * s * Math.sin(2 * p) + 1.5 * Math.sin(tick * 0.05));
                    case "coda" -> {
                        rx = (float) (8.0 * s + 5.0 * s * Math.sin(p * 1.5) + 2.0 * Math.sin(tick * 0.07));
                        rz = (float) (6.0 * Math.sin(p) * s + 3.0 * Math.sin(tick * 0.04));
                    }
                    default -> { }
                }
                lift = (float) (0.7 * s * Math.abs(Math.sin(p)));
            } else if (rig.kind == Kind.BACK && piece.part.equals("basso")) {
                rx = (float) (s * 38.0 + 2.5 * Math.sin(tick * 0.12));
            }
            place(rig, piece, rx, rz, lift);
        }
    }

    private Location anchor(Rig rig) {
        Location at = rig.owner.getLocation();
        float yaw = at.getYaw();
        double up = 0;
        if (rig.kind == Kind.HEAD && rig.owner instanceof Player player) {
            up = headHeight - (player.isSneaking() ? 0.3 : 0.0);
        } else if (rig.kind == Kind.BACK && rig.owner instanceof Player player) {
            up = shoulderHeight - (player.isSneaking() ? 0.3 : 0.0);
            yaw = player.getBodyYaw();
        }
        Location out = at.clone().add(0, up, 0);
        out.setYaw(yaw + extraYaw);
        out.setPitch(0f);
        return out;
    }

    private void place(Rig rig, Piece piece, float rx, float rz, float lift) {
        Location at = anchor(rig);
        float offset = 0f;
        if (rig.kind != Kind.HORSE && rig.owner instanceof Player player) {
            // Il pezzo viaggia come passeggero del giocatore (segue ogni movimento senza ritardo): se per un
            // teletrasporto e' sceso, lo si rimonta. Il punto d'attacco e' in cima al corpo: si compensa col
            // movimento del modello.
            if (!rig.owner.equals(piece.display.getVehicle())) {
                player.addPassenger(piece.display);
            }
            piece.display.setRotation(at.getYaw(), 0f);
            offset = (float) (at.getY() - rig.owner.getLocation().getY() - player.getHeight());
        } else {
            piece.display.teleport(at);
        }
        if (piece.lastX == rx && piece.lastZ == rz && piece.lastLift == lift && piece.lastOffset == offset) {
            return;
        }
        piece.lastX = rx;
        piece.lastZ = rz;
        piece.lastLift = lift;
        piece.lastOffset = offset;
        Vector3f translation = new Vector3f(piece.pivot.x / 16f, piece.pivot.y / 16f + lift / 16f + offset,
                piece.pivot.z / 16f);
        Quaternionf rotation = new Quaternionf().rotationZ((float) Math.toRadians(rz))
                .mul(new Quaternionf().rotationX((float) Math.toRadians(rx)));
        piece.display.setTransformation(new Transformation(translation, rotation, new Vector3f(1f, 1f, 1f),
                new Quaternionf()));
        piece.display.setInterpolationDelay(0);
        piece.display.setInterpolationDuration(rig.kind == Kind.HORSE ? 2 : 1);
    }
}
