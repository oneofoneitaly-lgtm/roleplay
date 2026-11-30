package it.adryh.scirocca.core.module;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.adryh.scirocca.api.module.SciroccaModule;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;

class ModuleManagerTest {

    private final List<String> events = new ArrayList<>();

    private static ModuleManager manager() {
        Logger logger = Logger.getLogger("test");
        logger.setLevel(Level.OFF);
        return new ModuleManager(logger, id -> !id.equals("off"));
    }

    private SciroccaModule module(String id, boolean fails, String... dependencies) {
        return new SciroccaModule() {
            @Override
            public String id() {
                return id;
            }

            @Override
            public Set<String> dependsOn() {
                return Set.of(dependencies);
            }

            @Override
            public void enable() {
                if (fails) {
                    throw new IllegalStateException("guasto");
                }
                events.add("on:" + id);
            }

            @Override
            public void disable() {
                events.add("off:" + id);
            }
        };
    }

    @Test
    void waitsForReadinessAndRespectsDependencies() {
        ModuleManager manager = manager();
        manager.register(module("market", false, "bank"));
        manager.register(module("bank", false));
        assertEquals(List.of(), events);

        manager.markReady();
        assertEquals(List.of("on:bank", "on:market"), events);
    }

    @Test
    void shutsDownInReverseOrder() {
        ModuleManager manager = manager();
        manager.markReady();
        manager.register(module("bank", false));
        manager.register(module("market", false, "bank"));
        events.clear();

        manager.disableAll();
        assertEquals(List.of("off:market", "off:bank"), events);
    }

    @Test
    void unregisteringDisablesDependentsFirst() {
        ModuleManager manager = manager();
        manager.markReady();
        manager.register(module("bank", false));
        manager.register(module("market", false, "bank"));
        events.clear();

        manager.unregister("bank");
        assertEquals(List.of("off:market", "off:bank"), events);
        assertFalse(manager.isEnabled("market"));
    }

    @Test
    void aFailureDoesNotStopOtherModules() {
        ModuleManager manager = manager();
        manager.register(module("broken", true));
        manager.register(module("child", false, "broken"));
        manager.register(module("healthy", false));
        manager.markReady();

        assertTrue(manager.isEnabled("healthy"));
        assertFalse(manager.isEnabled("broken"));
        assertFalse(manager.isEnabled("child"));
    }

    @Test
    void configurationAndDuplicatesAreHandled() {
        ModuleManager manager = manager();
        manager.markReady();
        manager.register(module("off", false));
        assertFalse(manager.isEnabled("off"));
        assertThrows(IllegalStateException.class, () -> manager.register(module("off", false)));
    }
}
