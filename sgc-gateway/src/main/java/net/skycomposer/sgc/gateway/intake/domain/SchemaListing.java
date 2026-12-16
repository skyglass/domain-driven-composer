package net.skycomposer.sgc.gateway.intake.domain;

import java.util.List;

/** What a client gets when it lists the declarations and registrations (ADR-173). */
public sealed interface SchemaListing {
    /** @param schemas the schemas the client sees, by name */
    record Listed(List<ListedSchema> schemas) implements SchemaListing {
        /** Keeps the list as it is. */
        public Listed {
            schemas = List.copyOf(schemas);
        }
    }

    /** @param refusal why the listing was refused */
    record Refused(Refusal refusal) implements SchemaListing {
    }
}
