package io.github.skyglass.ddc.gateway;

import java.util.List;

import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.ProblemDetail;

/**
 * The gateway's OpenAPI document (ADR-157). springdoc builds it from the controllers and their Javadoc; this class adds
 * its title and the problem-details schema of every error answer (ADR-48).
 */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfiguration {

    /** @return the document's title, version, and server */
    // [impl -> dsn~openapi-from-javadoc~1]
    @Bean
    public OpenAPI gatewayOpenApi() {
        return new OpenAPI()
                .info(new Info().title("Domain-Driven Composer Gateway API").version("v1").description(
                        "Administers the gateway. Every error answer is a problem detail with an error code and its mitigations."))
                .servers(List.of(new Server().url("/").description("The gateway instance that serves this document")))
                .components(new Components());
    }

    /** @return the customizer that adds the problem-details schema to the document's components */
    // [impl -> dsn~openapi-from-javadoc~1]
    @Bean
    public OpenApiCustomizer problemDetailsSchema() {
        return openApi -> {
            if (openApi.getComponents() == null) {
                openApi.components(new Components());
            }
            ModelConverters.getInstance().read(ProblemDetail.class)
                    .forEach((name, schema) -> openApi.getComponents().addSchemas(name, schema));
        };
    }
}
