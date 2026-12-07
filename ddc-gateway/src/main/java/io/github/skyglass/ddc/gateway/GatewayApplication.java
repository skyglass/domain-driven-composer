package io.github.skyglass.ddc.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Starts the gateway (ADR-1).
 */
@SpringBootApplication
public class GatewayApplication {
    /**
     * Starts the gateway.
     *
     * @param args command line arguments
     */
    public static void main(final String[] args) {
        SpringApplication.run(GatewayApplication.class, args);
    }
}
