package io.github.skyglass.fixtures.hexagonal.sample.domain;

import org.springframework.stereotype.Component;

/** A Spring bean in the domain, which ADR-20 forbids. */
@Component
public class ComponentInDomain {
}
