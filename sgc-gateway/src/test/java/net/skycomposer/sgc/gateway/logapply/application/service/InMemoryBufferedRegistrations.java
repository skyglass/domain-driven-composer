package net.skycomposer.sgc.gateway.logapply.application.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import net.skycomposer.sgc.gateway.BufferedRegistrations;

/** The buffered registrations in memory, with every end it was asked for. */
public final class InMemoryBufferedRegistrations implements BufferedRegistrations {
    private final Map<String, Set<String>> registered = new TreeMap<>();
    private final List<String> ended = new ArrayList<>();

    /**
     * @param reference the schema's reference
     * @param schema    the schema to register
     */
    public void register(final String reference, final String schema) {
        this.registered.computeIfAbsent(reference, any -> new TreeSet<>()).add(schema);
    }

    /** @return each ended registration as {@code reference/schema by who} */
    public List<String> ended() {
        return List.copyOf(this.ended);
    }

    @Override
    public Map<String, Set<String>> registered() {
        final Map<String, Set<String>> copy = new TreeMap<>();
        this.registered.forEach((reference, schemas) -> copy.put(reference, Set.copyOf(schemas)));
        return copy;
    }

    @Override
    public boolean end(final String reference, final String schema, final String endedBy) {
        final Set<String> schemas = this.registered.get(reference);
        if (schemas == null || !schemas.remove(schema)) {
            return false;
        }
        this.ended.add(reference + "/" + schema + " by " + endedBy);
        return true;
    }
}
