package it.adryh.scirocca.core.jobs;

import java.util.List;

/** Un lavoro definito in lavori.yml. */
public record Job(
        String id,
        String name,
        String color,
        String tag,
        String icon,
        long salaryCents,
        List<String> kit,
        boolean callable,
        boolean mayorAssignable,
        boolean police,
        boolean free) {
}
