package it.adryh.scirocca.api.interaction;

import org.bukkit.entity.Player;

/** Il menu aperto di un giocatore. Dopo la chiusura, {@link #show} non fa nulla. */
public interface MenuContext {

    Player viewer();

    InspectionTarget target();

    /** Sostituisce il contenuto del menu (sottomenu, risultati asincroni). */
    void show(InspectionCard card);

    void close();

    boolean isOpen();
}
