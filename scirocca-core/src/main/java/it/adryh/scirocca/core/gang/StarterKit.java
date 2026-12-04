package it.adryh.scirocca.core.gang;

import it.adryh.scirocca.core.city.CitySettings;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/**
 * L'equipaggiamento di partenza (citta.yml, {@code clan.kit}): spade e scudi di ferro, un'armatura
 * di ferro completa e provviste.
 */
public record StarterKit(int swords, int shields, boolean armor, int food) {

    /** Quanti riquadri liberi servono in inventario. */
    public int slots() {
        return swords + shields + (armor ? 4 : 0) + (food > 0 ? 1 : 0);
    }

    /** Gli oggetti del pacchetto, nell'ordine in cui si vedono nel menu. */
    public List<ItemStack> items() {
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < swords; i++) {
            items.add(new ItemStack(Material.IRON_SWORD));
        }
        for (int i = 0; i < shields; i++) {
            items.add(new ItemStack(Material.SHIELD));
        }
        if (armor) {
            items.add(new ItemStack(Material.IRON_HELMET));
            items.add(new ItemStack(Material.IRON_CHESTPLATE));
            items.add(new ItemStack(Material.IRON_LEGGINGS));
            items.add(new ItemStack(Material.IRON_BOOTS));
        }
        if (food > 0) {
            items.add(new ItemStack(Material.COOKED_BEEF, food));
        }
        return items;
    }

    static StarterKit load(CitySettings settings, boolean boss) {
        String path = "clan.kit." + (boss ? "capo" : "membro");
        return new StarterKit(Math.max(0, Math.min(8, settings.number(path + ".spade"))),
                Math.max(0, Math.min(8, settings.number(path + ".scudi"))),
                settings.flag(path + ".armatura"),
                Math.max(0, Math.min(64, settings.number(path + ".cibo"))));
    }
}
