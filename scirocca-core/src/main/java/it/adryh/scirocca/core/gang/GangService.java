package it.adryh.scirocca.core.gang;

import it.adryh.scirocca.core.city.CityRepository.MemberRow;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Copia in memoria di gang e membri, aggiornata dopo ogni scrittura riuscita. Thread principale. */
public final class GangService {

    private final Map<String, Gang> gangs = new LinkedHashMap<>();
    private final Map<UUID, MemberRow> members = new HashMap<>();

    public Collection<Gang> all() {
        return gangs.values();
    }

    public Optional<MemberRow> member(UUID uuid) {
        return Optional.ofNullable(members.get(uuid));
    }

    public Optional<Gang> gang(String id) {
        return Optional.ofNullable(gangs.get(id));
    }

    public Optional<Gang> gangOf(UUID uuid) {
        return member(uuid).flatMap(row -> gang(row.gangId()));
    }

    public List<MemberRow> membersOf(String gangId) {
        List<MemberRow> result = new ArrayList<>(members.values().stream()
                .filter(row -> row.gangId().equals(gangId))
                .toList());
        result.sort(Comparator.comparingInt(MemberRow::rank).reversed().thenComparing(MemberRow::name));
        return result;
    }

    public boolean sameGang(UUID first, UUID second) {
        MemberRow one = members.get(first);
        MemberRow two = members.get(second);
        return one != null && two != null && one.gangId().equals(two.gangId());
    }

    boolean taken(String name, String tag) {
        return gangs.values().stream()
                .anyMatch(gang -> gang.name().equalsIgnoreCase(name) || gang.tag().equalsIgnoreCase(tag));
    }

    void put(Gang gang) {
        gangs.put(gang.id(), gang);
    }

    void put(MemberRow member) {
        members.put(member.uuid(), member);
    }

    void removeMember(UUID uuid) {
        members.remove(uuid);
    }

    void removeGang(String id) {
        gangs.remove(id);
        members.values().removeIf(row -> row.gangId().equals(id));
    }

    void clear() {
        gangs.clear();
        members.clear();
    }
}
