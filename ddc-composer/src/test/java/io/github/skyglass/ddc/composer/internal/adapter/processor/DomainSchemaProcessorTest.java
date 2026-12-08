package io.github.skyglass.ddc.composer.internal.adapter.processor;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.composer.ProcessorCompilation;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class DomainSchemaProcessorTest {
    private static final String HEADER = "package fixture;\nimport io.github.skyglass.ddc.model.*;\n";

    @Test
    void writesTheDomainSchemaOfAnnotatedAggregatesAndEvents() {
        final Map<String, String> sources = new LinkedHashMap<>();
        sources.put("Account", HEADER + """
                @Aggregate("account")
                class Account {
                    @AggregateId String accountId;
                    @Field(type = "DECIMAL(12,2)") java.math.BigDecimal balance;
                    @Field boolean frozen;
                    String notMapped;
                    @CommandHandler void open() { }
                }
                """);
        sources.put("AccountOpened", HEADER + """
                @DomainEvent(aggregate = "account", channels = { "ledger", "audit" })
                record AccountOpened(String accountId, @Field(type = "TEXT") String owner) {}
                """);

        final ProcessorCompilation compilation = ProcessorCompilation.compile(sources);

        assertThat(compilation.errors()).isEmpty();
        assertThat(compilation.schema()).isPresent();
        final JsonNode schema = JsonMapper.builder().build().readTree(compilation.schema().orElseThrow());
        final JsonNode account = schema.get("aggregates").get(0);
        assertThat(account.get("name").asString()).isEqualTo("account");
        assertThat(account.get("identity").get("name").asString()).isEqualTo("accountId");
        assertThat(account.get("fields").toString()).contains("balance", "DECIMAL(12,2)", "frozen", "BOOLEAN")
                .doesNotContain("notMapped");
        final JsonNode opened = schema.get("events").get(0);
        assertThat(opened.get("name").asString()).isEqualTo("AccountOpened");
        assertThat(opened.get("version").asInt()).isEqualTo(1);
        assertThat(opened.get("aggregate").asString()).isEqualTo("account");
        assertThat(opened.get("fields").toString()).contains("accountId", "owner");
        assertThat(schema.get("channels")).hasToString("[\"audit\",\"ledger\"]");
        assertThat(compilation.schema().orElseThrow()).endsWith("\n");
    }

    @Test
    void reportsARefusalAndWritesNoSchema() {
        final ProcessorCompilation compilation = ProcessorCompilation.compile(Map.of("Account", HEADER + """
                @Aggregate("account")
                class Account {
                    @AggregateId String id;
                    @Field Object limits;
                }
                """));

        assertThat(compilation.succeeded()).isFalse();
        assertThat(compilation.errors()).singleElement().asString().contains("E-COMP-2");
        assertThat(compilation.schema()).isEmpty();
    }

    @Test
    void namesAnEventByItsDeclaredNameWithoutAnyAggregateInTheBuild() {
        final ProcessorCompilation compilation = ProcessorCompilation.compile(Map.of("Opened", HEADER + """
                @DomainEvent(name = "AccountOpened", version = 2, aggregate = "account")
                record Opened(String accountId) {}
                """));

        assertThat(compilation.errors()).isEmpty();
        assertThat(compilation.schema().orElseThrow()).contains("\"AccountOpened\"", "\"version\" : 2")
                .doesNotContain("\"Opened\"");
    }

    @Test
    void ignoresStaticFieldsAndRefusesAnArrayField() {
        final ProcessorCompilation compilation = ProcessorCompilation.compile(Map.of("Account", HEADER + """
                @Aggregate("account")
                class Account {
                    @Field static String KIND = "account";
                    @AggregateId String id;
                    @Field int[] limits;
                }
                """));

        assertThat(compilation.errors()).singleElement().asString().contains("E-COMP-2", "int[]")
                .doesNotContain("KIND");
    }

    @Test
    void writesNothingWithoutAnnotatedElements() {
        final ProcessorCompilation compilation = ProcessorCompilation.compile(Map.of("Plain",
                "package fixture;\nclass Plain {}\n"));

        assertThat(compilation.succeeded()).isTrue();
    }
}
