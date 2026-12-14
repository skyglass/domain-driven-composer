package io.github.skyglass.ddc.gateway.intake.internal.adapter.plugin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.database.spi.StatementKind;

class PluginStatementGrammarTest {

    @Test
    void itAnalyzesWithTheGrammarOfTheNamedPlugin() {
        assertThat(new PluginStatementGrammar("postgresql").analyze("DELETE FROM s.t").kind())
                .isEqualTo(StatementKind.WRITE);
    }

    @Test
    void aMissingPluginIsRefusedWithItsName() {
        assertThatIllegalStateException().isThrownBy(() -> new PluginStatementGrammar("oracle", List.of(), 200))
                .withMessageStartingWith("E-DDC-22").withMessageContaining("oracle")
                .withMessageContaining("ddc.gateway.database");
    }
}
