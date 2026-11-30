package it.adryh.scirocca.core.jobs;

import java.util.List;

/** Un lavoro definito in citta.yml. */
public record Job(
        String id,
        String name,
        String color,
        String tag,
        String icon,
        long salaryCents,
        List<String> kit,
        boolean callable,
        boolean mayorAssignable) {
}
