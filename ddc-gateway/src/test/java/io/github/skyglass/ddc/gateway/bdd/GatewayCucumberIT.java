package io.github.skyglass.ddc.gateway.bdd;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PUBLISH_QUIET_PROPERTY_NAME;

import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.IncludeTags;
import org.junit.platform.suite.api.SelectDirectories;
import org.junit.platform.suite.api.SelectPackages;
import org.junit.platform.suite.api.Suite;

/**
 * Runs the use-case scenarios of the gateway's bounded contexts ({@code doc/design/domain/<context>/requirements}) and
 * the harness feature with Cucumber against the running application (ADR-7). The composition context's scenarios
 * belong to the composer's suite. A scenario tagged only {@code @domain} is a domain-class rule, which
 * {@code DomainClassCucumberTest} runs; one tagged {@code @domain @integration} runs in both. Scenarios tagged
 * {@code @pending} are left out by {@code test.excludeTags}, so they are not even reported as skipped.
 */
@Suite
@IncludeEngines("cucumber")
@SelectDirectories({ "../doc/design/domain/access", "../doc/design/domain/operations", "../doc/design/domain/replication",
        "../doc/design/domain/statement-intake", "../doc/design/domain/write-intake",
        "../doc/design/domain/transaction-log", "../doc/design/domain/log-apply", "../doc/design/domain/log-operations" })
@SelectPackages("io.github.skyglass.ddc.gateway.bdd")
@IncludeTags("!domain | integration")
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "io.github.skyglass.ddc.gateway.bdd")
@ConfigurationParameter(key = PLUGIN_PROPERTY_NAME, value = "pretty")
@ConfigurationParameter(key = PLUGIN_PUBLISH_QUIET_PROPERTY_NAME, value = "true")
class GatewayCucumberIT {
}
