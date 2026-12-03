package it.adryh.scirocca.core.interaction;

import it.adryh.scirocca.api.interaction.InspectionCard;
import it.adryh.scirocca.api.interaction.InspectionTarget;
import it.adryh.scirocca.api.interaction.MenuAction;
import it.adryh.scirocca.api.interaction.MenuContext;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/**
 * Il menu di un singolo spettatore: TextDisplay per la grafica, entità Interaction per i click.
 * Le entità sono invisibili a tutti gli altri e non vengono mai salvate nel mondo.
 */
final class HologramMenu implements MenuContext {

    /** Scala del testo: a circa 2 blocchi di distanza resta leggibile senza coprire la scena. */
    private static final float SCALE = 0.45f;
    private static final float HOVER_SCALE = 0.54f;
    private static final int LINE_WIDTH = 170;
    /** A scala 1 un pixel di testo misura 1/40 di blocco. */
    private static final double BLOCKS_PER_PIXEL = 0.025 * SCALE;
    private static final double LINE_HEIGHT = 10 * BLOCKS_PER_PIXEL;
    private static final float BUTTON_HEIGHT = 0.16f;

    private static final Color CARD_BACKGROUND = Color.fromARGB(190, 14, 26, 43);
    private static final Color BUTTON_BACKGROUND = Color.fromARGB(210, 27, 43, 66);
    private static final Color HOVER_BACKGROUND = Color.fromARGB(240, 255, 107, 74);

    private record Button(TextDisplay label, Interaction hitbox, MenuAction action) {
    }

    private final InteractionServiceImpl service;
    private final Player viewer;
    private final InspectionTarget target;
    private final Location origin;
    private final Location anchor;
    private final Vector right;
    private final List<Entity> entities = new ArrayList<>();
    private final List<Button> buttons = new ArrayList<>();

    private Button hovered;
    private boolean open = true;
    private int ageTicks;

    HologramMenu(InteractionServiceImpl service, Player viewer, InspectionTarget target) {
        this.service = service;
        this.viewer = viewer;
        this.target = target;
        this.origin = viewer.getLocation().clone();

        Location eye = viewer.getEyeLocation();
        Vector toTarget = targetPoint(target).subtract(eye.toVector());
        Vector forward = toTarget.clone().setY(0);
        double horizontalDistance = forward.length();
        if (horizontalDistance < 0.05) {
            // Bersaglio esattamente sopra o sotto: si usa la direzione dello sguardo.
            double yaw = Math.toRadians(eye.getYaw());
            forward = new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
        } else {
            forward.multiply(1 / horizontalDistance);
        }
        double distance = Math.max(1.3, Math.min(2.1, horizontalDistance - 0.4));
        double height = -0.1 + Math.max(-0.35, Math.min(0.2, toTarget.getY() * 0.3));
        this.anchor = eye.clone().add(forward.clone().multiply(distance)).add(0, height, 0);
        this.anchor.setYaw(0);
        this.anchor.setPitch(0);
        this.right = new Vector(-forward.getZ(), 0, forward.getX());
    }

    private static Vector targetPoint(InspectionTarget target) {
        if (target instanceof InspectionTarget.OfEntity(var entity)) {
            return entity.getLocation().toVector().add(new Vector(0, entity.getHeight() * 0.7, 0));
        }
        InspectionTarget.OfBlock block = (InspectionTarget.OfBlock) target;
        return block.block().getLocation().toVector().add(new Vector(0.5, 0.5, 0.5));
    }

    @Override
    public Player viewer() {
        return viewer;
    }

    @Override
    public InspectionTarget target() {
        return target;
    }

    @Override
    public boolean isOpen() {
        return open;
    }

    @Override
    public void close() {
        if (open) {
            service.close(viewer);
        }
    }

    @Override
    public void show(InspectionCard card) {
        if (!open) {
            return;
        }
        removeEntities();
        ageTicks = 0;

        List<Component> content = new ArrayList<>();
        content.add(card.title());
        content.addAll(card.lines());
        double halfWidth = Math.min(LINE_WIDTH,
                content.stream().mapToInt(HologramMenu::estimatedPixels).max().orElse(0))
                * BLOCKS_PER_PIXEL / 2;
        double cardHeight = content.size() * LINE_HEIGHT;

        // Il testo di un TextDisplay cresce verso l'alto a partire dalla sua posizione.
        spawnText(anchor.clone().add(0, -cardHeight / 2, 0),
                Component.join(JoinConfiguration.newlines(), content), CARD_BACKGROUND);

        List<MenuAction> actions = new ArrayList<>(card.actions());
        actions.add(new MenuAction(service.closeLabel(), MenuContext::close));
        double radiusX = Math.max(0.95, Math.min(1.35, halfWidth + 0.35));
        double radiusY = Math.max(0.55, cardHeight / 2 + 0.2);
        List<RadialLayout.Offset> offsets = RadialLayout.ring(actions.size(), radiusX, radiusY);

        for (int i = 0; i < actions.size(); i++) {
            MenuAction action = actions.get(i);
            RadialLayout.Offset offset = offsets.get(i);
            Location at = anchor.clone()
                    .add(right.clone().multiply(offset.right()))
                    .add(0, offset.up() - BUTTON_HEIGHT / 2.0, 0);
            TextDisplay label = spawnText(at, action.label(), BUTTON_BACKGROUND);
            float width = (float) Math.max(0.28,
                    Math.min(0.8, estimatedPixels(action.label()) * BLOCKS_PER_PIXEL + 0.08));
            buttons.add(new Button(label, spawnHitbox(at, width), action));
        }

        // L'interpolazione parte solo dopo che il client ha ricevuto l'entità.
        List<Entity> current = List.copyOf(entities);
        service.later(() -> current.forEach(entity -> {
            if (entity instanceof TextDisplay display && display.isValid()) {
                animate(display, SCALE);
            }
        }), 2);
    }

    private static int estimatedPixels(Component component) {
        return PlainTextComponentSerializer.plainText().serialize(component).length() * 6;
    }

    private TextDisplay spawnText(Location at, Component text, Color background) {
        TextDisplay display = at.getWorld().spawn(at, TextDisplay.class, entity -> {
            prepare(entity);
            entity.text(text);
            entity.setBillboard(Display.Billboard.CENTER);
            entity.setSeeThrough(true);
            entity.setLineWidth(LINE_WIDTH);
            entity.setDefaultBackground(false);
            entity.setBackgroundColor(background);
            entity.setBrightness(new Display.Brightness(15, 15));
            entity.setTransformation(scaled(0.05f));
        });
        reveal(display);
        return display;
    }

    private Interaction spawnHitbox(Location at, float width) {
        Interaction hitbox = at.getWorld().spawn(at, Interaction.class, entity -> {
            prepare(entity);
            entity.setInteractionWidth(width);
            entity.setInteractionHeight(BUTTON_HEIGHT);
            entity.setResponsive(true);
        });
        reveal(hitbox);
        return hitbox;
    }

    private void prepare(Entity entity) {
        entity.setVisibleByDefault(false);
        entity.setPersistent(false);
        entity.getPersistentDataContainer().set(service.menuKey(), PersistentDataType.BYTE, (byte) 1);
    }

    private void reveal(Entity entity) {
        entities.add(entity);
        viewer.showEntity(service.plugin(), entity);
    }

    private static Transformation scaled(float scale) {
        return new Transformation(new Vector3f(), new AxisAngle4f(),
                new Vector3f(scale, scale, scale), new AxisAngle4f());
    }

    private static void animate(TextDisplay display, float scale) {
        display.setInterpolationDelay(0);
        display.setInterpolationDuration(3);
        display.setTransformation(scaled(scale));
    }

    /** @return {@code false} se il menu va chiuso */
    boolean tick(int elapsed, int timeoutTicks, double maxTargetDistance) {
        ageTicks += elapsed;
        if (ageTicks > timeoutTicks || !viewer.isOnline() || viewer.isDead()) {
            return false;
        }
        Location position = viewer.getLocation();
        if (!position.getWorld().equals(origin.getWorld()) || position.distanceSquared(origin) > 2.5 * 2.5) {
            return false;
        }
        if (target instanceof InspectionTarget.OfEntity(var entity)) {
            if (!entity.isValid()
                    || !entity.getWorld().equals(position.getWorld())
                    || entity.getLocation().distanceSquared(position) > maxTargetDistance * maxTargetDistance) {
                return false;
            }
        }
        updateHover();
        return true;
    }

    private void updateHover() {
        Location eye = viewer.getEyeLocation();
        Vector start = eye.toVector();
        Vector direction = eye.getDirection();
        Button looking = null;
        double nearest = Double.MAX_VALUE;
        for (Button button : buttons) {
            BoundingBox box = button.hitbox().getBoundingBox();
            RayTraceResult hit = box.rayTrace(start, direction, 4.0);
            if (hit == null) {
                continue;
            }
            double distance = hit.getHitPosition().distanceSquared(start);
            if (distance < nearest) {
                nearest = distance;
                looking = button;
            }
        }
        if (looking == hovered) {
            return;
        }
        if (hovered != null) {
            hovered.label().setBackgroundColor(BUTTON_BACKGROUND);
            animate(hovered.label(), SCALE);
        }
        if (looking != null) {
            looking.label().setBackgroundColor(HOVER_BACKGROUND);
            animate(looking.label(), HOVER_SCALE);
            viewer.playSound(viewer.getLocation(), "minecraft:block.note_block.hat", 0.3f, 1.8f);
        }
        hovered = looking;
    }

    /** @return l'azione associata all'entità cliccata, oppure {@code null} */
    MenuAction actionFor(UUID entityId) {
        for (Button button : buttons) {
            if (button.hitbox().getUniqueId().equals(entityId)) {
                return button.action();
            }
        }
        return null;
    }

    /** @return il pulsante che lo spettatore sta puntando, oppure {@code null} */
    UUID hoveredHitbox() {
        return hovered == null ? null : hovered.hitbox().getUniqueId();
    }

    /** Chiamato solo dal service, che ha già rimosso la sessione. */
    void destroy() {
        open = false;
        removeEntities();
    }

    private void removeEntities() {
        entities.forEach(Entity::remove);
        entities.clear();
        buttons.clear();
        hovered = null;
    }
}
