package net.skycomposer.sgc.gateway.writeintake.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class AsynchronousTransactionTest {
    // [utest -> dsn~buffered-asynchronous-writes~1]
    @Test
    void digestsNullsEmptyValuesAndBoundariesApart() {
        final java.util.function.Function<List<String>, String> digest = values -> new AsynchronousTransaction(
                "rewind-bank", "transfers", List.of(new AsynchronousTransaction.Write("INSERT", values)),
                java.util.Optional.of("k"), "transfers", "teller").digest();
        assertThat(digest.apply(java.util.Arrays.asList((String) null))).isNotEqualTo(digest.apply(List.of("")));
        assertThat(digest.apply(List.of("ab", "c"))).isNotEqualTo(digest.apply(List.of("a", "bc")));
        assertThat(digest.apply(List.of("7"))).isEqualTo(digest.apply(List.of("7"))).hasSize(64);
    }
}
