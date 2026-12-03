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
        List<String> appoints,
        boolean police,
        boolean free) {
}
