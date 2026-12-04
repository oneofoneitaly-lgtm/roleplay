package it.adryh.scirocca.core.gang;

import it.adryh.scirocca.api.bank.Money;
import it.adryh.scirocca.core.city.City;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;

/** L'armeria del clan: spade, scudi e armature medievali pagate dalla cassa (citta.yml, {@code clan.armeria}). */
record ClanGear(Material item, int amount, String name, long priceCents) {

    static List<ClanGear> load(City city) {
        List<ClanGear> gear = new ArrayList<>();
        for (Map<?, ?> entry : city.settings().raw().getMapList("clan.armeria")) {
            Material item = Material.matchMaterial(String.valueOf(entry.get("oggetto")));
            if (item == null) {
                continue;
            }
            Object amount = entry.get("quantita");
            Object name = entry.get("nome");
            Object price = entry.get("prezzo");
            gear.add(new ClanGear(item, amount instanceof Number number ? Math.max(1, Math.min(64, number.intValue())) : 1,
                    name == null ? item.name() : name.toString(),
                    price == null ? 0 : Money.parse(price.toString()).orElse(0)));
        }
        return gear;
    }
}
