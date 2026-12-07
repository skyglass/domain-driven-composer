package io.github.skyglass.ddc.gateway.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.Date;

import org.junit.jupiter.api.Test;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;

import io.github.skyglass.fixtures.jvmdefaults.KeepsAZonelessTime;

/** A time the product keeps is an {@code Instant} or carries its zone (ADR-135), so it means one moment everywhere. */
class TimeZoneRulesArchitectureTest {
    static final ArchRule TIMES_CARRY_A_ZONE = noFields().should().haveRawType(LocalDateTime.class).orShould()
            .haveRawType(Date.class).orShould().haveRawType("java.sql.Timestamp").allowEmptyShould(true)
            .because("ADR-135: a stored time is an Instant or carries its zone");

    // [utest -> dsn~no-jvm-defaults~1]
    @Test
    void productionCodeKeepsNoZonelessTime() {
        TIMES_CARRY_A_ZONE.check(ProductionClasses.ALL);
    }

    // [utest -> dsn~no-jvm-defaults~1]
    @Test
    void detectsAZonelessTime() {
        final var classes = new ClassFileImporter().importClasses(KeepsAZonelessTime.class);
        assertThatThrownBy(() -> TIMES_CARRY_A_ZONE.check(classes)).isInstanceOf(AssertionError.class)
                .hasMessageContaining("recordedAt").hasMessageContaining("legacy");
    }
}
