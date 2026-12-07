package io.github.skyglass.ddc.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import io.swagger.v3.oas.models.OpenAPI;
import org.junit.jupiter.api.Test;

class OpenApiConfigurationTest {
    private final OpenApiConfiguration configuration = new OpenApiConfiguration();

    // [utest -> dsn~openapi-from-javadoc~1]
    @Test
    void describesTheGatewayApi() {
        final OpenAPI document = configuration.gatewayOpenApi();
        assertThat(document.getInfo().getTitle()).isEqualTo("Domain-Driven Composer Gateway API");
        assertThat(document.getServers()).singleElement().satisfies(server -> assertThat(server.getUrl()).isEqualTo("/"));
    }

    // [utest -> dsn~openapi-from-javadoc~1]
    @Test
    void addsTheProblemDetailsSchemaToADocumentWithoutComponents() {
        final OpenAPI document = new OpenAPI();
        configuration.problemDetailsSchema().customise(document);
        assertThat(document.getComponents().getSchemas()).containsKey("ProblemDetail");
    }

    // [utest -> dsn~openapi-from-javadoc~1]
    @Test
    void addsTheProblemDetailsSchemaNextToTheDocumentsComponents() {
        final OpenAPI document = configuration.gatewayOpenApi();
        configuration.problemDetailsSchema().customise(document);
        assertThat(document.getComponents().getSchemas()).containsKey("ProblemDetail");
    }
}
