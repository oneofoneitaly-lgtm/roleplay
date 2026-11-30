package it.adryh.scirocca.api.module;

import java.util.Set;

/** Unità funzionale caricabile e scaricabile dal Core. Tutti i metodi girano sul thread principale. */
public interface SciroccaModule {

    /** Identificatore stabile, usato anche in config.yml sotto {@code modules.<id>}. */
    String id();

    /** Moduli che devono essere attivi prima di questo. */
    default Set<String> dependsOn() {
        return Set.of();
    }

    void enable();

    /** Deve essere sicuro anche se {@link #enable()} è fallito a metà. */
    void disable();
}
