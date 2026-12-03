package it.adryh.scirocca.core.module;

import it.adryh.scirocca.api.module.ModuleRegistry;
import it.adryh.scirocca.api.module.SciroccaModule;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Attiva i moduli rispettando le dipendenze e li spegne in ordine inverso. */
public final class ModuleManager implements ModuleRegistry {

    private final Logger logger;
    private final Predicate<String> enabledByConfig;
    private final Map<String, SciroccaModule> registered = new LinkedHashMap<>();
    /** Ordine di attivazione. */
    private final Set<String> enabled = new LinkedHashSet<>();
    private final Set<String> failed = new HashSet<>();
    private boolean ready;

    public ModuleManager(Logger logger, Predicate<String> enabledByConfig) {
        this.logger = logger;
        this.enabledByConfig = enabledByConfig;
    }

    @Override
    public void register(SciroccaModule module) {
        if (registered.putIfAbsent(module.id(), module) != null) {
            throw new IllegalStateException("Modulo già registrato: " + module.id());
        }
        resolve();
    }

    /** Chiamato dal Core quando le risorse condivise (database) sono disponibili. */
    public void markReady() {
        ready = true;
        resolve();
        states().forEach((id, state) -> {
            if (!state.equals("attivo")) {
                logger.warning("Modulo " + id + ": " + state);
            }
        });
    }

    @Override
    public void unregister(String moduleId) {
        deactivate(moduleId);
        registered.remove(moduleId);
        failed.remove(moduleId);
    }

    @Override
    public boolean isEnabled(String moduleId) {
        return enabled.contains(moduleId);
    }

    public void disableAll() {
        ready = false;
        List<String> order = new ArrayList<>(enabled);
        Collections.reverse(order);
        order.forEach(this::deactivate);
    }

    /** Stato leggibile di ogni modulo, nell'ordine di registrazione. */
    public Map<String, String> states() {
        Map<String, String> states = new LinkedHashMap<>();
        registered.forEach((id, module) -> {
            if (enabled.contains(id)) {
                states.put(id, "attivo");
            } else if (failed.contains(id)) {
                states.put(id, "errore (vedi console)");
            } else if (!enabledByConfig.test(id)) {
                states.put(id, "disattivato in config.yml");
            } else {
                Set<String> missing = new LinkedHashSet<>(module.dependsOn());
                missing.removeAll(enabled);
                states.put(id, missing.isEmpty() ? "in attesa" : "mancano dipendenze " + missing);
            }
        });
        return states;
    }

    private void resolve() {
        if (!ready) {
            return;
        }
        boolean progress = true;
        while (progress) {
            progress = false;
            for (SciroccaModule module : List.copyOf(registered.values())) {
                String id = module.id();
                if (enabled.contains(id) || failed.contains(id) || !enabledByConfig.test(id)
                        || !enabled.containsAll(module.dependsOn())) {
                    continue;
                }
                progress |= activate(module);
            }
        }
    }

    private boolean activate(SciroccaModule module) {
        try {
            module.enable();
            enabled.add(module.id());
            logger.info("Modulo attivato: " + module.id());
            return true;
        } catch (RuntimeException e) {
            failed.add(module.id());
            logger.log(Level.SEVERE, "Attivazione fallita per il modulo " + module.id(), e);
            safeDisable(module);
            return false;
        }
    }

    private void deactivate(String moduleId) {
        if (!enabled.contains(moduleId)) {
            return;
        }
        // Prima chi dipende da questo modulo.
        List<String> order = new ArrayList<>(enabled);
        Collections.reverse(order);
        for (String other : order) {
            SciroccaModule candidate = registered.get(other);
            if (candidate != null && candidate.dependsOn().contains(moduleId)) {
                deactivate(other);
            }
        }
        enabled.remove(moduleId);
        safeDisable(registered.get(moduleId));
        logger.info("Modulo disattivato: " + moduleId);
    }

    private void safeDisable(SciroccaModule module) {
        try {
            module.disable();
        } catch (RuntimeException e) {
            logger.log(Level.SEVERE, "Errore nello spegnimento del modulo " + module.id(), e);
        }
    }
}
