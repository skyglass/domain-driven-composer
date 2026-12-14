package io.github.skyglass.ddc.gateway.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;

/**
 * The classes that admit a client by its identity provider roles reach no database connection, so an admission never
 * waits for PostgreSQL; PostgreSQL's own grant check stays with PostgreSQL (ADR-145, maintainer, 2026-12-07).
 */
class AuthorizationHotPathArchitectureTest {
    private static final String[] ADMISSION = { "io.github.skyglass.ddc.gateway.access.domain.ClientAdmission",
        "io.github.skyglass.ddc.gateway.access.domain.RepeatedRefusals",
        "io.github.skyglass.ddc.gateway.access.application.service.ClientAuthorizerUseCase",
        "io.github.skyglass.ddc.gateway.access.application.service.RepeatedRefusalAlerterUseCase",
        "io.github.skyglass.ddc.gateway.access.application.service.TokenLoginAdmitterUseCase" };

    static ArchRule admissionReachesNoDatabase(final String... admission) {
        return noClasses().that(DescribedPredicate.describe("admit a client by its roles",
                (JavaClass type) -> Arrays.asList(admission).contains(type.getName()))).should().dependOnClassesThat()
                .resideInAnyPackage("java.sql..", "javax.sql..", "org.springframework.jdbc..",
                        "io.github.skyglass.ddc.database.postgresql..")
                .because("an admission decides from the identity provider alone and never waits for the database "
                        + "(ADR-145)");
    }

    // [utest -> dsn~postgresql-authorizes-keycloak-admits~1]
    @Test
    void theAdmissionReachesNoDatabase() {
        admissionReachesNoDatabase(ADMISSION).check(ProductionClasses.ALL);
    }

    @Test
    void refusesAnAdmissionThatOpensAConnection() {
        final JavaClasses sample = new ClassFileImporter().importClasses(ClientAuthorizerUseCase.class);
        final ArchRule rule = admissionReachesNoDatabase(ClientAuthorizerUseCase.class.getName());
        assertThatThrownBy(() -> rule.check(sample)).isInstanceOf(AssertionError.class)
                .hasMessageContaining("java.sql.DriverManager");
    }

    /** A sample with the name of the use case that asks the database, which the rule refuses. */
    static final class ClientAuthorizerUseCase {
        java.sql.Connection connection() throws java.sql.SQLException {
            return java.sql.DriverManager.getConnection("jdbc:postgresql://localhost/sample");
        }
    }
}
