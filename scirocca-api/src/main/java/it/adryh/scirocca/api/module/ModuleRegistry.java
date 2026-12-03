package it.adryh.scirocca.api.module;

public interface ModuleRegistry {

    /**
     * Registra un modulo. Viene attivato subito se il Core è pronto e le dipendenze sono attive,
     * altrimenti appena entrambe le condizioni sono soddisfatte.
     *
     * @throws IllegalStateException se l'id è già registrato
     */
    void register(SciroccaModule module);

    /** Disattiva il modulo (e prima quelli che dipendono da lui) e lo rimuove. */
    void unregister(String moduleId);

    boolean isEnabled(String moduleId);
}
