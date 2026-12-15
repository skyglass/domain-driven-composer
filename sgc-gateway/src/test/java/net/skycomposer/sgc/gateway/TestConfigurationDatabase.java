package net.skycomposer.sgc.gateway;

import org.springframework.test.context.DynamicPropertyRegistry;

import net.skycomposer.sgc.testsupport.SharedTestDatabase;

/** Points the gateway's configuration database at the shared PostgreSQL container (ADR-35), its password a file (ADR-137). */
public final class TestConfigurationDatabase {

    private TestConfigurationDatabase() {
    }

    /** @param registry the test's dynamic properties */
    public static void register(final DynamicPropertyRegistry registry) {
        final var database = SharedTestDatabase.container();
        registry.add("spring.datasource.url", database::getJdbcUrl);
        registry.add("spring.datasource.username", database::getUsername);
        registry.add("sgc.gateway.configuration-database.password", SharedTestDatabase::passwordReference);
    }
}
