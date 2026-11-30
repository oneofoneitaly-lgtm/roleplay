package it.adryh.scirocca.api.interaction;

import org.bukkit.entity.Player;

/**
 * Aggiunge contenuti alla scheda di un bersaglio. Se non conosce il bersaglio non aggiunge nulla.
 * Gira sul thread principale: niente I/O qui dentro, i dati lenti si caricano dentro le azioni.
 */
@FunctionalInterface
public interface InspectionProvider {

    void contribute(Player viewer, InspectionTarget target, InspectionCard.Builder card);
}
