package io.github.skyglass.ddc.gateway.bdd;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import io.cucumber.spring.CucumberContextConfiguration;
import io.github.skyglass.ddc.testsupport.SharedTestDatabase;

/**
 * The one Spring context of all the gateway's Cucumber scenarios: the application on a random port, with its
 * configuration database in the shared PostgreSQL container (ADR-35). Each use case's fixture is added here as it
 * comes.
 */
// [impl -> dsn~cucumber-acceptance-tests~1]
@CucumberContextConfiguration
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class CucumberSpringConfiguration {

    @DynamicPropertySource
    static void configurationDatabase(final DynamicPropertyRegistry registry) {
        final var database = SharedTestDatabase.container();
        registry.add("spring.datasource.url", database::getJdbcUrl);
        registry.add("spring.datasource.username", database::getUsername);
        registry.add("spring.datasource.password", database::getPassword);
    }
}
