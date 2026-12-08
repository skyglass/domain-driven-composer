package io.github.skyglass.ddc.composer.domain;

import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jmolecules.ddd.annotation.ValueObject;

import io.github.skyglass.ddc.errors.ErrorMessage;

/**
 * The domain type of a domain field: the kind of value a database plugin stores in its column, with the precision and
 * scale of a decimal ({@code dom~domain-type~1}).
 *
 * @param kind      the kind of value
 * @param precision the number of digits of a decimal, otherwise 0
 * @param scale     the digits after the decimal point of a decimal, otherwise 0
 */
@ValueObject
public record DomainType(Kind kind, int precision, int scale) {
    /** The supported domain types, as a developer writes them. */
    public static final String SUPPORTED = "TEXT, INTEGER, DECIMAL(p,s), BOOLEAN, TIMESTAMP, UUID, JSON";

    private static final String BIG_DECIMAL = "java.math.BigDecimal";
    private static final Pattern DECIMAL = Pattern.compile("DECIMAL\\((\\d{1,4}),(\\d{1,4})\\)");
    private static final Map<String, Kind> INFERRED = Map.of("java.lang.String", Kind.TEXT, "int", Kind.INTEGER,
            "java.lang.Integer", Kind.INTEGER, "long", Kind.INTEGER, "java.lang.Long", Kind.INTEGER, "boolean",
            Kind.BOOLEAN, "java.lang.Boolean", Kind.BOOLEAN, "java.time.Instant", Kind.TIMESTAMP, "java.util.UUID",
            Kind.UUID);

    /** The kinds of value a domain field can hold. */
    public enum Kind {
        /** Text of any length. */
        TEXT,
        /** A whole number. */
        INTEGER,
        /** A decimal number with a fixed precision and scale. */
        DECIMAL,
        /** True or false. */
        BOOLEAN,
        /** A point in time. */
        TIMESTAMP,
        /** A universally unique identifier. */
        UUID,
        /** A JSON document. */
        JSON
    }

    /**
     * The domain type of a field from the type it declares and its Java type.
     *
     * @param field    the field's place, such as {@code Account.balance}
     * @param javaType the field's Java type, qualified, or a primitive's name
     * @param declared the declared domain type, such as {@code DECIMAL(12,2)}; empty to infer it from the Java type
     * @return the field's domain type
     * @throws DomainRuleViolation if the declared type is unknown or does not fit the Java type, or if no domain type
     *                             can be inferred
     */
    // [impl -> dsn~build-time-repository-generation~1]
    public static DomainType of(final String field, final String javaType, final String declared) {
        if (declared.isBlank()) {
            return inferred(field, javaType);
        }
        final DomainType type = parsed(field, declared.strip());
        if (!type.fits(javaType)) {
            throw new DomainRuleViolation(field, ErrorMessage.error("E-COMP-5")
                    .message("The field {{field|uq}} declares the domain type {{type}}, which does not fit its Java type {{javaType|uq}}.",
                            field, type.toString(), javaType)
                    .mitigation("Declare a domain type that fits {{javaType|uq}}, or change the Java type: {{supported|uq}}.",
                            javaType, SUPPORTED));
        }
        return type;
    }

    private static DomainType inferred(final String field, final String javaType) {
        if (BIG_DECIMAL.equals(javaType)) {
            throw new DomainRuleViolation(field, ErrorMessage.error("E-COMP-3")
                    .message("The decimal field {{field|uq}} names no precision and scale.", field)
                    .mitigation("Declare them, for example @Field(type = \"DECIMAL(12,2)\")."));
        }
        final Kind kind = INFERRED.get(javaType);
        if (kind == null) {
            throw new DomainRuleViolation(field, ErrorMessage.error("E-COMP-2")
                    .message("The field {{field|uq}} has the Java type {{javaType|uq}}, which no domain type stores.",
                            field, javaType)
                    .mitigation("Use a Java type of one of the supported domain types: {{supported|uq}}.", SUPPORTED));
        }
        return new DomainType(kind, 0, 0);
    }

    private static DomainType parsed(final String field, final String declared) {
        final Matcher decimal = DECIMAL.matcher(declared);
        if (decimal.matches()) {
            final int precision = Integer.parseInt(decimal.group(1));
            final int scale = Integer.parseInt(decimal.group(2));
            if (precision >= 1 && scale <= precision) {
                return new DomainType(Kind.DECIMAL, precision, scale);
            }
        } else if (simple().contains(declared)) {
            return new DomainType(Kind.valueOf(declared), 0, 0);
        }
        throw new DomainRuleViolation(field, ErrorMessage.error("E-COMP-4")
                .message("The field {{field|uq}} declares the unknown domain type {{type}}.", field, declared)
                .mitigation("Declare one of the supported domain types, a decimal with a precision of at least 1 and a scale up to it: {{supported|uq}}.",
                        SUPPORTED));
    }

    private static Set<String> simple() {
        return Set.of("TEXT", "INTEGER", "BOOLEAN", "TIMESTAMP", "UUID", "JSON");
    }

    private boolean fits(final String javaType) {
        return switch (this.kind) {
        case DECIMAL -> BIG_DECIMAL.equals(javaType);
        case JSON -> "java.lang.String".equals(javaType);
        default -> this.kind == INFERRED.get(javaType);
        };
    }

    /** @return the type as a developer writes it, for example {@code DECIMAL(12,2)} */
    @Override
    public String toString() {
        return this.kind == Kind.DECIMAL ? "DECIMAL(" + this.precision + "," + this.scale + ")" : this.kind.name();
    }
}
