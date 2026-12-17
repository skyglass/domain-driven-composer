package net.skycomposer.sgc.gateway.access.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import org.jmolecules.ddd.annotation.ValueObject;

import net.skycomposer.sgc.database.spi.SchemaGrants;
import net.skycomposer.sgc.database.spi.SessionRole;
import net.skycomposer.sgc.errors.ErrorMessage;

/**
 * What PostgreSQL's catalog said about the grants on one schema at its last refresh, and how it decides a role's
 * asynchronous write as PostgreSQL would ({@code dom~grant-snapshot~1}, ADR-146).
 *
 * @param grants    the grants of every login role that may use the schema
 * @param refreshed when the catalog was last read for it
 */
@ValueObject
public record GrantSnapshot(SchemaGrants grants, Instant refreshed) {
    private static final String DENIED = "42501";
    private static final String NOT_SUPPORTED = "0A000";
    private static final String NOT_KNOWN = "57P03";
    private static final String RETRY = "Send the write again in a few seconds; if it keeps failing, the operator checks "
            + "that the gateway can read the reference's catalog (sgc.gateway.authorization.snapshot-max-age).";

    /** Validates the snapshot. */
    public GrantSnapshot {
        Objects.requireNonNull(grants, "grants must not be null");
        Objects.requireNonNull(refreshed, "refreshed must not be null");
    }

    /**
     * @param role   the role the session runs as
     * @param write  the write
     * @param now    the time of the decision
     * @param maxAge how old the snapshot may be
     * @return why PostgreSQL would refuse the write, or why the snapshot cannot decide it; empty when it is allowed
     */
    // [impl -> dsn~grant-snapshot-as-events~1]
    public Optional<GrantRefusal> refusal(final SessionRole role, final GrantedWrite write, final Instant now,
            final Duration maxAge) {
        final Optional<String> undecidable = write.undecidable();
        if (undecidable.isPresent()) {
            return Optional.of(new GrantRefusal(NOT_SUPPORTED, ErrorMessage.error("E-SGC-126")
                    .message("The gateway cannot decide from the grants whether {{role}} may make {{write}} "
                            + "asynchronously.", role.login(), undecidable.get())
                    .mitigation("Send the write synchronously, without the marker /* sgc: async */.").toString()));
        }
        if (role.changed()) {
            return Optional.of(new GrantRefusal(NOT_SUPPORTED, ErrorMessage.error("E-SGC-124")
                    .message("The session changed its role with SET ROLE or SET SESSION AUTHORIZATION, so the "
                            + "gateway takes no asynchronous write of it.")
                    .mitigation("Run RESET ROLE first, or send the write synchronously.").toString()));
        }
        final Optional<SchemaGrants.Table> table = this.grants.table(write.table());
        if (now.isAfter(this.refreshed.plus(maxAge)) || table.isEmpty()) {
            return Optional.of(notKnown(write));
        }
        final SchemaGrants.RoleGrants roleGrants = this.grants.roles().get(role.login());
        if (roleGrants == null) {
            return Optional.of(denied(role, "USAGE on schema " + write.schema()));
        }
        final SchemaGrants.TablePrivileges privileges = roleGrants.tables().getOrDefault(write.table(),
                new SchemaGrants.TablePrivileges(Set.of(), Set.of(), Set.of(), false, false));
        if (table.get().rowSecurity() && !privileges.bypassRowSecurity()) {
            return Optional.of(new GrantRefusal(NOT_SUPPORTED, ErrorMessage.error("E-SGC-123")
                    .message("The table {{table}} has row-level security, whose policies the gateway cannot evaluate "
                            + "before the write is applied.", qualified(write))
                    .mitigation("Send the write synchronously, without the marker /* sgc: async */.").toString()));
        }
        return missing(table.get(), roleGrants, privileges, write).map(privilege -> denied(role, privilege));
    }

    /**
     * @param write  the write
     * @param now    the time of the decision
     * @param maxAge how old the snapshot may be
     * @return whether the snapshot is young enough and knows the write's table and every column it names; a table or a
     *         column created after the refresh is not in it yet
     */
    // [impl -> dsn~grant-snapshot-as-events~1]
    public boolean covers(final GrantedWrite write, final Instant now, final Duration maxAge) {
        return !now.isAfter(this.refreshed.plus(maxAge)) && covers(write);
    }

    /**
     * @param write the write
     * @return whether the snapshot knows the write's table and every column it names
     */
    public boolean covers(final GrantedWrite write) {
        return this.grants.table(write.table()).map(table -> table.columns().containsAll(write.written())
                && table.columns().containsAll(write.read())).orElse(false);
    }

    /**
     * @param write the write
     * @return the refusal of a write whose grants the gateway does not know
     */
    public static GrantRefusal notKnown(final GrantedWrite write) {
        return new GrantRefusal(NOT_KNOWN, ErrorMessage.error("E-SGC-125")
                .message("The gateway does not know the grants on {{table}} now, so it takes no asynchronous write "
                        + "of it.", qualified(write))
                .mitigation(RETRY).toString());
    }

    private static Optional<String> missing(final SchemaGrants.Table table, final SchemaGrants.RoleGrants role,
            final SchemaGrants.TablePrivileges privileges, final GrantedWrite write) {
        final String name = qualified(write);
        final Optional<String> written = switch (write.kind()) {
            case INSERT -> firstMissing(write.everyColumn() ? table.columns() : write.written(), privileges.insert())
                    .map(column -> "INSERT on " + name + " (" + column + ")")
                    .or(() -> table.columns().stream().filter(column -> !writes(write, column))
                            .map(column -> table.defaultSequences().get(column)).filter(Objects::nonNull)
                            .filter(sequence -> !role.sequences().contains(sequence)).findFirst()
                            .map(sequence -> "USAGE on sequence " + sequence));
            case UPDATE -> firstMissing(write.written(), privileges.update())
                    .map(column -> "UPDATE on " + name + " (" + column + ")");
            case DELETE -> privileges.delete() ? Optional.empty() : Optional.of("DELETE on " + name);
            case MERGE -> Optional.of("MERGE on " + name);
        };
        return written.or(() -> firstMissing(table.columns().stream().filter(write.read()::contains).toList(),
                privileges.select()).map(column -> "SELECT on " + name + " (" + column + ")"));
    }

    private static boolean writes(final GrantedWrite write, final String column) {
        return write.everyColumn() || write.written().contains(column);
    }

    private static Optional<String> firstMissing(final List<String> columns, final Set<String> held) {
        return columns.stream().filter(column -> !held.contains(column)).findFirst();
    }

    private static GrantRefusal denied(final SessionRole role, final String privilege) {
        return new GrantRefusal(DENIED, ErrorMessage.error("E-SGC-122")
                .message("Role {{role}} lacks {{privilege|uq}}, so PostgreSQL would refuse the write.", role.login(),
                        privilege)
                .mitigation("Ask the DBA to grant the privilege; the gateway takes the write once its next grant "
                        + "snapshot shows it (sgc.gateway.authorization.snapshot-interval).")
                .toString());
    }

    private static String qualified(final GrantedWrite write) {
        return write.schema() + "." + write.table();
    }
}
