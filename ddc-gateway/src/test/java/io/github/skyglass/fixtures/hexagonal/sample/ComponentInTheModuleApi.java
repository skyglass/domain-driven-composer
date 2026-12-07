package io.github.skyglass.fixtures.hexagonal.sample;

import org.springframework.stereotype.Component;

/** A Spring bean in a module's API, which ADR-20 forbids. */
@Component
public class ComponentInTheModuleApi {
}
