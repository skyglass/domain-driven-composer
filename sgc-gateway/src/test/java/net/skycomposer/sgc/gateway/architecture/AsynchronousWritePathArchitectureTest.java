package net.skycomposer.sgc.gateway.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.SQLException;

import org.junit.jupiter.api.Test;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Intake of an asynchronous transaction writes nothing per client transaction to a database (ADR-149): the classes that
 * take, log, and count an asynchronous transaction reach no JDBC, no Spring transaction, and no adapter of the
 * configuration database, not even through another class. The answer waits only for the write log in object storage
 * and the instance group.
 */
class AsynchronousWritePathArchitectureTest {
    private static final String[] WRITE_PATH = {
        "net.skycomposer.sgc.gateway.writeintake.domain..",
        "net.skycomposer.sgc.gateway.writeintake.application.service..",
        "net.skycomposer.sgc.gateway.writeintake.internal.adapter.intake..",
        "net.skycomposer.sgc.gateway.writeintake.internal.adapter.objectstorage.." };

    static final ArchRule INTAKE_REACHES_NO_DATABASE = noClasses().that()
            .resideInAnyPackage(WRITE_PATH).and().haveSimpleNameNotEndingWith("Configuration").should().transitivelyDependOnClassesThat().resideInAnyPackage("java.sql..", "javax.sql..",
                    "org.springframework.jdbc..", "org.springframework.transaction..",
                    "net.skycomposer.sgc.gateway..internal.adapter.postgresql..")
            .allowEmptyShould(true)
            .because("ADR-149: an asynchronous transaction is answered once its batch is durable in the write log, "
                    + "and only the apply writes to the database, one commit per batch");

    // [utest -> dsn~buffered-asynchronous-writes~1]
    @Test
    void theAsynchronousWritePathReachesNoDatabase() {
        INTAKE_REACHES_NO_DATABASE.check(ProductionClasses.ALL);
    }

    // [utest -> dsn~buffered-asynchronous-writes~1]
    @Test
    void detectsAWritePathClassThatReachesJdbcThroughAnother() {
        final JavaClasses classes = new ClassFileImporter().importClasses(LoggingWithACommit.class,
                CommittingHelper.class);
        assertThatThrownBy(() -> noClasses().that().haveSimpleName("LoggingWithACommit").should()
                .transitivelyDependOnClassesThat().resideInAnyPackage("java.sql..").check(classes))
                .hasMessageContaining("LoggingWithACommit").hasMessageContaining("java.sql.Connection");
    }

    private static final class LoggingWithACommit {
        void log(final Connection connection) throws SQLException {
            CommittingHelper.commit(connection);
        }
    }

    private static final class CommittingHelper {
        static void commit(final Connection connection) throws SQLException {
            connection.commit();
        }
    }
}
