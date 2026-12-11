package io.github.skyglass.ddc.jdbc;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class PlaceholdersTest {
    static Stream<Arguments> statements() {
        return Stream.of(Arguments.of("SELECT 1", 0), Arguments.of("UPDATE a SET b = ? WHERE c = ?", 2),
                Arguments.of("SELECT '?' , \"?\" , ?", 1), Arguments.of("SELECT ? -- ?\n, ?", 2),
                Arguments.of("SELECT /* ? */ ?", 1), Arguments.of("SELECT $$ ? $$, ?", 1),
                Arguments.of("SELECT $tag$ ? $tag$, ?", 1), Arguments.of("SELECT $1, ?", 1),
                Arguments.of("SELECT '{}'::jsonb ?? 'a', ?", 1), Arguments.of("SELECT 'open", 0),
                Arguments.of("SELECT -- open", 0), Arguments.of("SELECT /* open", 0), Arguments.of("SELECT $x$ open", 0),
                Arguments.of("SELECT $", 0));
    }

    @ParameterizedTest
    @MethodSource("statements")
    void countsThePlaceholdersAsPostgresqlsDriverDoes(final String sql, final int count) {
        assertThat(Placeholders.count(sql)).isEqualTo(count);
    }
}
