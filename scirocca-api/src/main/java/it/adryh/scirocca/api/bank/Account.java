package it.adryh.scirocca.api.bank;

public record Account(AccountId id, String name, long balanceCents) {
}
