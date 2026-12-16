package net.skycomposer.sgc.gateway.bdd;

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
 * lives in the test package of its domain class, whose package the glue lists as each context gains its first domain
 * class, without the Spring glue of {@code bdd}; scenarios tagged {@code @pending} are left out by
 * {@code test.excludeTags}.
 */
@Suite
@IncludeEngines("cucumber")
@SelectDirectories({ "../doc/design/domain/access", "../doc/design/domain/operations", "../doc/design/domain/replication",
        "../doc/design/domain/statement-intake", "../doc/design/domain/write-intake",
        "../doc/design/domain/transaction-log", "../doc/design/domain/log-apply", "../doc/design/domain/log-operations" })
@IncludeTags("domain")
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "net.skycomposer.sgc.gateway.intake.domain,net.skycomposer.sgc.gateway.access.domain,"
        + "net.skycomposer.sgc.gateway.operations.domain,net.skycomposer.sgc.gateway.writeintake.domain,"
        + "net.skycomposer.sgc.gateway.logapply.domain")
@ConfigurationParameter(key = OBJECT_FACTORY_PROPERTY_NAME, value = "io.cucumber.core.backend.DefaultObjectFactory")
@ConfigurationParameter(key = PLUGIN_PROPERTY_NAME, value = "pretty")
@ConfigurationParameter(key = PLUGIN_PUBLISH_QUIET_PROPERTY_NAME, value = "true")
class DomainClassCucumberTest {
}
