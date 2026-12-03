package it.adryh.scirocca.api.interaction;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;

/** Contenuto di un menu: scheda centrale (titolo e righe) più pulsanti disposti ad anello. */
public record InspectionCard(Component title, List<Component> lines, List<MenuAction> actions) {

    /** Oltre questo numero i pulsanti si sovrappongono. Il tasto "Chiudi" è aggiunto dal Core. */
    public static final int MAX_ACTIONS = 6;

    public InspectionCard {
        lines = List.copyOf(lines);
        actions = List.copyOf(actions);
        if (actions.size() > MAX_ACTIONS) {
            throw new IllegalArgumentException("Massimo " + MAX_ACTIONS + " azioni per scheda");
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Più moduli contribuiscono alla stessa scheda. */
    public static final class Builder {

        private Component title;
        private final List<Component> lines = new ArrayList<>();
        private final List<MenuAction> actions = new ArrayList<>();

        private Builder() {
        }

        /** Vince il primo titolo impostato (cioè il provider con priorità più alta). */
        public Builder title(Component value) {
            if (title == null) {
                title = value;
            }
            return this;
        }

        public Builder line(Component value) {
            lines.add(value);
            return this;
        }

        /** Le azioni oltre il limite vengono ignorate. */
        public Builder action(Component label, java.util.function.Consumer<MenuContext> onClick) {
            if (actions.size() < MAX_ACTIONS) {
                actions.add(new MenuAction(label, onClick));
            }
            return this;
        }

        public boolean isEmpty() {
            return title == null && lines.isEmpty() && actions.isEmpty();
        }

        public InspectionCard build() {
            return new InspectionCard(title == null ? Component.empty() : title, lines, actions);
        }
    }
}
