package io.github.skyglass.ddc.composer.bdd;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PUBLISH_QUIET_PROPERTY_NAME;

import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.IncludeTags;
import org.junit.platform.suite.api.SelectDirectories;
import org.junit.platform.suite.api.Suite;

/**
 * Runs the use-case scenarios of the composition context ({@code doc/design/domain/composition/requirements}) with
 * Cucumber against the composer's annotation processor, the way a developer's build runs it (ADR-7). A scenario tagged
 * only {@code @domain} is a domain-class rule, which {@code ComposerDomainClassCucumberTest} runs; scenarios tagged
 * {@code @pending} are left out by {@code test.excludeTags}.
 */
@Suite
@IncludeEngines("cucumber")
@SelectDirectories("../doc/design/domain/composition")
@IncludeTags("!domain | integration")
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "io.github.skyglass.ddc.composer.bdd")
@ConfigurationParameter(key = PLUGIN_PROPERTY_NAME, value = "pretty")
@ConfigurationParameter(key = PLUGIN_PUBLISH_QUIET_PROPERTY_NAME, value = "true")
class ComposerCucumberIT {
}
