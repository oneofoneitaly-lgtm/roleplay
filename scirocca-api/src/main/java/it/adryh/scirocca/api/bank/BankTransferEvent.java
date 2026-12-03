package it.adryh.scirocca.api.bank;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/**
 * Emesso sul thread principale dopo un trasferimento riuscito. È l'aggancio per
 * notifiche del telefono, antiriciclaggio, statistiche di mercato e log giornalistici.
 */
public final class BankTransferEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final TransferRequest request;

    public BankTransferEvent(TransferRequest request) {
        this.request = request;
    }

    public TransferRequest request() {
        return request;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
