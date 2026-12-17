package net.skycomposer.sgc.database.spi;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * What a database's catalog says about the grants on one schema, as the database itself resolves them: for every login
 * role that may use the schema, its privileges on each table, whether held directly, through {@code PUBLIC}, through a
 * role, or as owner (ADR-146).
 *
 * @param schema the schema
 * @param tables its tables, with their columns, in the database's order
 * @param roles  the grants of each login role that may use the schema, by role name
 */
public record SchemaGrants(String schema, List<Table> tables, Map<String, RoleGrants> roles) {

    /** Copies the tables and the roles. */
    public SchemaGrants {
        tables = List.copyOf(tables);
        roles = Map.copyOf(roles);
    }

    /**
     * @param name a table's name
     * @return the table of that name, or empty when the schema has none
     */
    public Optional<Table> table(final String name) {
        return this.tables.stream().filter(table -> table.name().equals(name)).findFirst();
    }

    /**
     * A table of the schema.
     *
     * @param name             its name
     * @param columns          its columns, in order
     * @param rowSecurity      whether row-level security applies to a role that does not bypass it
     * @param defaultSequences the sequence, with its schema, of each column whose default takes the next value of one
     */
    public record Table(String name, List<String> columns, boolean rowSecurity, Map<String, String> defaultSequences) {
        /** Copies the columns and the sequences. */
        public Table {
            columns = List.copyOf(columns);
            defaultSequences = Map.copyOf(defaultSequences);
        }
    }

    /**
     * The grants of one role on the schema.
     *
     * @param tables    its privileges on each table it holds any privilege on, by table name
     * @param sequences the sequences of column defaults it may use, each with its schema
     */
    public record RoleGrants(Map<String, TablePrivileges> tables, Set<String> sequences) {
        /** Copies the tables and the sequences. */
        public RoleGrants {
            tables = Map.copyOf(tables);
            sequences = Set.copyOf(sequences);
        }
    }

    /**
     * A role's privileges on one table.
     *
     * @param select            the columns it may read
     * @param insert            the columns it may insert into
     * @param update            the columns it may update
     * @param delete            whether it may delete rows
     * @param bypassRowSecurity whether row-level security does not apply to it on this table
     */
    public record TablePrivileges(Set<String> select, Set<String> insert, Set<String> update, boolean delete,
            boolean bypassRowSecurity) {
        /** Copies the columns. */
        public TablePrivileges {
            select = Set.copyOf(select);
            insert = Set.copyOf(insert);
            update = Set.copyOf(update);
        }
    }
}
