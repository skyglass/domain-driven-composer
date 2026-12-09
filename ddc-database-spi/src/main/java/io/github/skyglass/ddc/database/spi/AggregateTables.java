package io.github.skyglass.ddc.database.spi;

import java.util.List;

/**
 * What a dialect needs to create an aggregate's tables, in no database's terms.
 *
 * @param aggregate the aggregate's name, such as {@code account}; its tables are named after it
 * @param identity  the column of the aggregate's identity
 * @param fields    the columns of its other fields, in the order they are declared
 */
public record AggregateTables(String aggregate, Column identity, List<Column> fields) {
    /** @param fields the columns of its other fields, copied */
    public AggregateTables {
        fields = List.copyOf(fields);
    }
}
