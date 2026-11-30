package it.adryh.scirocca.core.gang;

import it.adryh.scirocca.core.city.CitySettings;
import java.util.List;

/**
 * Il pacchetto di partenza (citta.yml, {@code gang.kit}): armi di WeaponMechanics, un
 * giubbotto del colore della gang e provviste.
 */
public record StarterKit(List<String> weapons, int food) {

    /** Quanti riquadri liberi servono in inventario: armi, giubbotto e provviste. */
    public int slots() {
        return weapons.size() + 1 + (food > 0 ? 1 : 0);
    }

    static StarterKit load(CitySettings settings, boolean boss) {
        String path = "gang.kit." + (boss ? "capo" : "membro");
        return new StarterKit(settings.raw().getStringList(path + ".armi"),
                Math.max(0, Math.min(64, settings.number(path + ".cibo"))));
    }
}
