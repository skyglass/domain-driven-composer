package io.github.skyglass.ddc.gateway.bdd;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.OBJECT_FACTORY_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PUBLISH_QUIET_PROPERTY_NAME;

import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.IncludeTags;
import org.junit.platform.suite.api.SelectDirectories;
import org.junit.platform.suite.api.Suite;

/**
 * Runs the scenarios of every domain class of the gateway's bounded contexts
 * ({@code doc/design/domain/<context>/domain/<domain_class>.feature}, tagged {@code @domain}) with Cucumber on domain
 * objects, in the unit-test phase and without Spring (ADR-7, ADR-41). Its glue, {@code <DomainClass>DomainAcceptanceTest},
 * lives in the test package of its domain class; scenarios tagged {@code @pending} are left out by
 * {@code test.excludeTags}.
 *
 * <p>
 * {@code failIfNoTests = false} only until the gateway's first domain class with a business rule
 * ({@code keep-the-gateways-configuration-as-events-in-a-configuration-database}), which removes it.
 */
// [impl -> dsn~cucumber-acceptance-tests~1]
@Suite(failIfNoTests = false)
@IncludeEngines("cucumber")
@SelectDirectories({ "../doc/design/domain/access", "../doc/design/domain/operations", "../doc/design/domain/replication",
        "../doc/design/domain/statement-intake" })
@IncludeTags("domain")
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "io.github.skyglass.ddc.gateway")
@ConfigurationParameter(key = OBJECT_FACTORY_PROPERTY_NAME, value = "io.cucumber.core.backend.DefaultObjectFactory")
@ConfigurationParameter(key = PLUGIN_PROPERTY_NAME, value = "pretty")
@ConfigurationParameter(key = PLUGIN_PUBLISH_QUIET_PROPERTY_NAME, value = "true")
class DomainClassCucumberTest {
}
