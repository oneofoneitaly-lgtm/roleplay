package it.adryh.scirocca.core.interaction;

import it.adryh.scirocca.api.interaction.InspectionCard;
import it.adryh.scirocca.api.interaction.InspectionProvider;
import it.adryh.scirocca.api.interaction.InspectionTarget;
import it.adryh.scirocca.api.interaction.MenuContext;
import it.adryh.scirocca.core.text.Messages;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Statistic;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** Schede di base: persone e oggetti esposti nelle cornici. */
final class DefaultInspectors implements InspectionProvider {

    static final String ID = "scirocca:base";

    private final Messages messages;

    DefaultInspectors(Messages messages) {
        this.messages = messages;
    }

    @Override
    public void contribute(Player viewer, InspectionTarget target, InspectionCard.Builder card) {
        if (!(target instanceof InspectionTarget.OfEntity(var entity))) {
            return;
        }
        if (entity instanceof Player subject && !subject.equals(viewer) && viewer.canSee(subject)) {
            describePlayer(subject, card);
        } else if (entity instanceof ItemFrame frame) {
            describeItem(frame.getItem(), card);
        }
    }

    private void describePlayer(Player subject, InspectionCard.Builder card) {
        long hours = subject.getStatistic(Statistic.PLAY_ONE_MINUTE) / (20L * 60 * 60);
        card.title(messages.get("inspect-player-title", Placeholder.unparsed("player", subject.getName())))
                .line(messages.get("inspect-player-time",
                        Placeholder.unparsed("hours", Long.toString(hours))))
                .line(messages.get(healthKey(subject)))
                .action(messages.get("menu-greet"), menu -> greet(menu, subject));
    }

    private static String healthKey(Player subject) {
        AttributeInstance maximum = subject.getAttribute(Attribute.MAX_HEALTH);
        double ratio = subject.getHealth() / (maximum == null ? 20.0 : maximum.getValue());
        if (ratio > 0.75) {
            return "inspect-health-good";
        }
        return ratio > 0.35 ? "inspect-health-hurt" : "inspect-health-critical";
    }

    private void greet(MenuContext menu, Player subject) {
        Player viewer = menu.viewer();
        menu.close();
        if (!subject.isOnline()) {
            return;
        }
        messages.send(viewer, "greet-sent", Placeholder.unparsed("player", subject.getName()));
        messages.send(subject, "greet-received", Placeholder.unparsed("player", viewer.getName()));
        subject.playSound(subject.getLocation(), "minecraft:block.note_block.pling", 0.6f, 1.2f);
    }

    private void describeItem(ItemStack item, InspectionCard.Builder card) {
        if (item.getType().isAir()) {
            card.title(messages.get("inspect-frame-empty"));
            return;
        }
        ItemMeta meta = item.getItemMeta();
        Component name = meta != null && meta.hasDisplayName()
                ? meta.displayName()
                : Component.translatable(item.getType().translationKey());
        card.title(name).line(messages.get("inspect-item-amount",
                Placeholder.unparsed("amount", Integer.toString(item.getAmount()))));
    }
}
