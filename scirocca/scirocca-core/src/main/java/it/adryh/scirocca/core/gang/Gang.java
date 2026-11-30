package it.adryh.scirocca.core.gang;

import it.adryh.scirocca.api.bank.AccountId;

/** Una gang e la sua cassa. */
public record Gang(String id, String name, String tag) {

    public AccountId account() {
        return new AccountId("gang:" + id);
    }
}
