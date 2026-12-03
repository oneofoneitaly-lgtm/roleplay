package it.adryh.scirocca.api.interaction;

import org.bukkit.entity.Player;

public interface InteractionService {

    /** I provider con priorità più alta vengono chiamati per primi. Un id esistente viene sostituito. */
    void registerProvider(String id, int priority, InspectionProvider provider);

    void unregisterProvider(String id);

    /** @return {@code false} se il modulo è spento o nessun provider ha contenuti per il bersaglio */
    boolean open(Player viewer, InspectionTarget target);

    void close(Player viewer);
}
