package io.github.skyglass.ddc.database.spi;

/**
 * A column of a result, with the database's own type and its neutral type (ADR-151).
 *
 * @param label     the column's label, its name unless the statement renamed it
 * @param type      the neutral type, as {@code java.sql.JDBCType} names it, such as {@code NUMERIC}
 * @param typeName  the database's own name of the type, such as {@code int4}
 * @param precision the precision or length, 0 when the type has none
 * @param scale     the scale, 0 when the type has none
 * @param nullable  whether the column may be {@code NULL}
 */
public record ResultColumn(String label, String type, String typeName, int precision, int scale, boolean nullable) {
}
