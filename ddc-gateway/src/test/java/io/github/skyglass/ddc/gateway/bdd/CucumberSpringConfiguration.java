package io.github.skyglass.ddc.gateway.bdd;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import io.github.skyglass.ddc.gateway.TestConfigurationDatabase;
import io.github.skyglass.ddc.gateway.TestProtocolConnector;
import io.cucumber.spring.CucumberContextConfiguration;

/**
 * The one Spring context of all the gateway's Cucumber scenarios: the application on a random port, with its
 * configuration database in the shared PostgreSQL container (ADR-35), and its protocol connector in front of that
 * container. Each use case's fixture is added here as it
 * comes.
 */
@CucumberContextConfiguration
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class CucumberSpringConfiguration {

    @DynamicPropertySource
    static void configurationDatabase(final DynamicPropertyRegistry registry) {
        TestConfigurationDatabase.register(registry);
        TestProtocolConnector.register(registry);
    }
}
