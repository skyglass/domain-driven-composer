package io.github.skyglass.ddc.database.postgresql;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.database.spi.ProviderSession;
import io.github.skyglass.ddc.database.spi.ResultColumn;
import io.github.skyglass.ddc.database.spi.ResultRows;
import io.github.skyglass.ddc.database.spi.StatementResult;
import io.github.skyglass.ddc.database.spi.StructureCatalog.FunctionArity;
import io.github.skyglass.ddc.database.spi.StructureCatalog.RelationStructure;

/** Reads the catalog's answers into structures; {@code PostgresqlStructureCatalogIT} runs the queries on PostgreSQL. */
class PostgresqlStructureCatalogTest {
    private final PostgresqlStructureCatalog catalog = new PostgresqlStructureCatalog();

    @Test
    void readsARelationsColumnsAndItsCompositeColumns() throws Exception {
        final ProviderSession session = answering(Map.of("pg_attribute", List.of(List.of("id", false),
                List.of("payee", true), new ArrayList<>(java.util.Arrays.asList(null, null)))));
        assertThat(this.catalog.relation(session, "transfers", "transfer")).contains(new RelationStructure("transfers",
                "transfer", Set.of("id", "payee"), Set.of("payee")));
        assertThat(this.catalog.relation(answering(Map.of()), "transfers", "transfr")).isEmpty();
    }

    @Test
    void readsTheAritiesOfAFunctionAndWhetherASchemaOrATypeExists() throws Exception {
        final ProviderSession session = answering(Map.of("pg_proc", List.of(List.of(2, 1, false), List.of(1, 0, true)),
                "pg_namespace WHERE", List.of(List.of(1)), "pg_type t JOIN", List.of(List.of(1))));
        assertThat(this.catalog.functions(session, "transfers", "fee")).containsExactly(new FunctionArity(2, 1, false),
                new FunctionArity(1, 0, true));
        assertThat(this.catalog.schemaExists(session, "transfers")).isTrue();
        assertThat(this.catalog.typeExists(session, "transfers", "party")).isTrue();
        assertThat(this.catalog.schemaExists(answering(Map.of()), "nosuch")).isFalse();
    }

    @Test
    void aStatementWithoutRowsAnswersNothing() throws Exception {
        final ProviderSession session = session(sql -> new StatementResult.UpdateCount(0));
        assertThat(this.catalog.functions(session, "transfers", "fee")).isEmpty();
    }

    /** A session whose statements answer the rows of the first key their SQL contains, in chunks of one. */
    private static ProviderSession answering(final Map<String, List<List<Object>>> answers) {
        return session(sql -> new StatementResult.Rows(rows(answers.entrySet().stream()
                .filter(answer -> sql.contains(answer.getKey())).map(Map.Entry::getValue).findFirst()
                .orElse(List.of()))));
    }

    private static ResultRows rows(final List<List<Object>> all) {
        final List<List<Object>> left = new ArrayList<>(all);
        return new ResultRows() {
            @Override
            public List<ResultColumn> columns() {
                return List.of();
            }

            @Override
            public List<List<Object>> fetch(final int maximum) {
                return left.isEmpty() ? List.of() : List.of(left.removeFirst());
            }

            @Override
            public void close() {
                left.clear();
            }
        };
    }

    private static ProviderSession session(final java.util.function.Function<String, StatementResult> answer) {
        return (ProviderSession) Proxy.newProxyInstance(ProviderSession.class.getClassLoader(),
                new Class<?>[] {ProviderSession.class}, (proxy, method, arguments) -> {
                    if (!method.getName().equals("prepare")) {
                        throw new UnsupportedOperationException(method.getName());
                    }
                    final String sql = (String) arguments[0];
                    return Proxy.newProxyInstance(ProviderSession.class.getClassLoader(),
                            new Class<?>[] {ProviderSession.PreparedStatement.class}, (statement, call, values) -> switch (
                                    call.getName()) {
                                case "execute" -> answer.apply(sql);
                                case "close" -> null;
                                default -> throw new UnsupportedOperationException(call.getName());
                            });
                });
    }
}
