package it.adryh.scirocca.core.gang;

import it.adryh.scirocca.api.bank.AccountId;

/** Una gang, il suo colore e la sua cassa. */
public record Gang(String id, String name, String tag, GangColor color) {

    public AccountId account() {
        return new AccountId("gang:" + id);
    }
}
