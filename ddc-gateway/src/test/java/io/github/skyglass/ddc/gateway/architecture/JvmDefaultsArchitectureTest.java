package io.github.skyglass.ddc.gateway.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Set;

import io.github.skyglass.ddc.gateway.JvmDefaultsStartupCheck;
import org.junit.jupiter.api.Test;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaCall;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;

import io.github.skyglass.fixtures.jvmdefaults.UsesJvmDefaults;

/**
 * The same build answers the same on every host (ADR-135): production code never uses the JVM's default time zone,
 * locale, or charset.
 */
class JvmDefaultsArchitectureTest {

    /** A call whose result depends on a default of the JVM: owner, name, and parameter types. */
    private record Forbidden(String owner, String name, List<String> parameters) {
    }

    private static final Set<Forbidden> FORBIDDEN = Set.of(
            new Forbidden("java.time.ZoneId", "systemDefault", List.of()),
            new Forbidden("java.util.TimeZone", "getDefault", List.of()),
            new Forbidden("java.time.Clock", "systemDefaultZone", List.of()),
            new Forbidden("java.util.Locale", "getDefault", List.of()),
            new Forbidden("java.util.Locale", "getDefault", List.of("java.util.Locale$Category")),
            new Forbidden("java.nio.charset.Charset", "defaultCharset", List.of()),
            new Forbidden("java.lang.String", "format", List.of("java.lang.String", "[Ljava.lang.Object;")),
            new Forbidden("java.lang.String", "formatted", List.of("[Ljava.lang.Object;")),
            new Forbidden("java.lang.String", "toLowerCase", List.of()),
            new Forbidden("java.lang.String", "toUpperCase", List.of()),
            new Forbidden("java.lang.String", "getBytes", List.of()),
            new Forbidden("java.lang.String", "<init>", List.of("[B")),
            new Forbidden("java.lang.String", "<init>", List.of("[B", "int", "int")),
            new Forbidden("java.util.Date", "<init>", List.of()),
            new Forbidden("java.time.LocalDateTime", "now", List.of()),
            new Forbidden("java.time.LocalDate", "now", List.of()),
            new Forbidden("java.time.LocalTime", "now", List.of()),
            new Forbidden("java.time.ZonedDateTime", "now", List.of()),
            new Forbidden("java.time.OffsetDateTime", "now", List.of()));

    private static final DescribedPredicate<JavaCall<?>> DEPENDS_ON_A_JVM_DEFAULT = DescribedPredicate
            .describe("depends on the JVM's default time zone, locale, or charset", call -> FORBIDDEN.contains(
                    new Forbidden(call.getTarget().getOwner().getName(), call.getTarget().getName(), call.getTarget()
                            .getRawParameterTypes().stream().map(JavaClass::getName).toList())));

    // JvmDefaultsStartupCheck reads the default charset only to refuse a JVM whose default is not UTF-8; the JDBC
    // driver's ApplicationZone reads the zone of the application that uses the driver.
    static final ArchRule NO_JVM_DEFAULTS = noClasses().that().doNotBelongToAnyOf(JvmDefaultsStartupCheck.class)
            .and().doNotHaveFullyQualifiedName("io.github.skyglass.ddc.jdbc.ApplicationZone")
            .should().callCodeUnitWhere(DEPENDS_ON_A_JVM_DEFAULT)
            .because("ADR-135: the same build answers the same on every host, container, and replay");

    // [utest -> dsn~no-jvm-defaults~1]
    @Test
    void productionCodeNeverUsesTheJvmsDefaults() {
        NO_JVM_DEFAULTS.check(ProductionClasses.ALL);
    }

    // [utest -> dsn~no-jvm-defaults~1]
    @Test
    void detectsEveryDefaultOfTheFixture() {
        final JavaClasses fixture = new ClassFileImporter().importClasses(UsesJvmDefaults.class);
        assertThatThrownBy(() -> NO_JVM_DEFAULTS.check(fixture)).isInstanceOf(AssertionError.class)
                .hasMessageContaining("systemDefault").hasMessageContaining("toLowerCase")
                .hasMessageContaining("getBytes").hasMessageContaining("Date.<init>")
                .hasMessageContaining("LocalDateTime.now");
    }
}
