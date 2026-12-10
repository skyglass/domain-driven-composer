package io.github.skyglass.ddc.gateway.intake.domain;

import org.jmolecules.ddd.annotation.ValueObject;

/** What the gateway found where database providers are installed: a provider, or one that cannot be loaded. */
public sealed interface ProviderDiscovery {
    /**
     * A provider that loaded.
     *
     * @param name   its name, also the scheme of its references' addresses
     * @param source where it came from, its class and jar
     */
    @ValueObject
    record Found(String name, String source) implements ProviderDiscovery {
    }

    /**
     * A provider that cannot be loaded.
     *
     * @param reason why, as the loader reported it
     */
    @ValueObject
    record Broken(String reason) implements ProviderDiscovery {
    }
}
