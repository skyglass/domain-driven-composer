package io.github.skyglass.ddc.gateway.architecture;

import static com.tngtech.archunit.core.domain.JavaCall.Predicates.target;
import static com.tngtech.archunit.core.domain.properties.HasName.Predicates.name;
import static com.tngtech.archunit.core.domain.properties.HasOwner.Predicates.With.owner;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import java.net.Socket;
import java.sql.DriverManager;

import org.junit.jupiter.api.Test;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Every connection to a database is opened by the one class of its kind that sets its login timeout, so a login never
 * hangs on an unreachable database (maintainer, 2026-12-07): JDBC connections by {@code SecretPasswordDataSource},
 * and the protocol relay's sockets by the PostgreSQL plugin's {@code ReferenceConnector}.
 */
class DatabaseLoginTimeoutArchitectureTest {
    private static final String DATA_SOURCE = "io.github.skyglass.ddc.gateway.SecretPasswordDataSource";
    private static final String CONNECTOR = "io.github.skyglass.ddc.database.postgresql.ReferenceConnector";

    static final ArchRule ONLY_THE_DATA_SOURCE_OPENS_JDBC_CONNECTIONS = noClasses().that()
            .doNotHaveFullyQualifiedName(DATA_SOURCE).should()
            .callMethodWhere(target(owner(type(DriverManager.class))).and(target(name("getConnection"))))
            .because("only SecretPasswordDataSource sets the login timeout of a JDBC connection");

    // its nested shim socket, which PostgreSQL's JDBC driver needs as a Socket, connects through it (DB-8)
    static final ArchRule ONLY_THE_REFERENCE_CONNECTOR_OPENS_SOCKETS = noClasses().that()
            .doNotHaveFullyQualifiedName(CONNECTOR).and().doNotHaveFullyQualifiedName(CONNECTOR + "$ShimSocket")
            .should()
            .callConstructorWhere(target(owner(DescribedPredicate.describe("a socket",
                    (JavaClass owner) -> owner.isAssignableTo(Socket.class)))))
            .because("only ReferenceConnector sets the connect and login timeouts of a database's socket");

    private static DescribedPredicate<JavaClass> type(final Class<?> type) {
        return DescribedPredicate.describe(type.getName(), owner -> owner.isEquivalentTo(type));
    }

    @Test
    void onlyTheDataSourceOpensJdbcConnections() {
        ONLY_THE_DATA_SOURCE_OPENS_JDBC_CONNECTIONS.check(ProductionClasses.ALL);
    }

    @Test
    void onlyTheReferenceConnectorOpensSockets() {
        ONLY_THE_REFERENCE_CONNECTOR_OPENS_SOCKETS.check(ProductionClasses.ALL);
    }
}
