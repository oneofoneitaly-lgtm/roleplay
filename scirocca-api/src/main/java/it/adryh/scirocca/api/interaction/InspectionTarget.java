package it.adryh.scirocca.api.interaction;

import org.bukkit.block.Block;
import org.bukkit.entity.Entity;

/** Ciò che il giocatore sta ispezionando. */
public sealed interface InspectionTarget {

    /** Un giocatore, un veicolo, una cornice, un NPC... */
    record OfEntity(Entity entity) implements InspectionTarget {
    }

    record OfBlock(Block block) implements InspectionTarget {
    }
}
