package io.github.skyglass.ddc.composer.bdd;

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
 * Runs the scenarios of every domain class of the composition context
 * ({@code doc/design/domain/composition/domain/<domain_class>.feature}, tagged {@code @domain}) with Cucumber on
 * domain objects, in the unit-test phase (ADR-7, ADR-41). Its glue, {@code <DomainClass>DomainAcceptanceTest}, lives in
 * the test package of its domain class.
 */
@Suite
@IncludeEngines("cucumber")
@SelectDirectories("../doc/design/domain/composition")
@IncludeTags("domain")
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "io.github.skyglass.ddc.composer.domain")
@ConfigurationParameter(key = OBJECT_FACTORY_PROPERTY_NAME, value = "io.cucumber.core.backend.DefaultObjectFactory")
@ConfigurationParameter(key = PLUGIN_PROPERTY_NAME, value = "pretty")
@ConfigurationParameter(key = PLUGIN_PUBLISH_QUIET_PROPERTY_NAME, value = "true")
class ComposerDomainClassCucumberTest {
}
