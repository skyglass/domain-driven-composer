package io.github.skyglass.ddc.errors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;

class ErrorMessageTest {

    // [utest -> dsn~error-codes-with-mitigations~1]
    @Test
    void buildsTheCodeTheMessageAndItsMitigation() {
        final ErrorMessage message = ErrorMessage.error("E-DDC-1")
                .message("The secret {{location}} is unavailable after {{attempts}} attempts.", "vault:a/b#c", 3)
                .mitigation("Check that the gateway may read {{path|uq}}.", Path.of("/run/secret"));
        assertThat(message.code()).isEqualTo("E-DDC-1");
        assertThat(message).hasToString("E-DDC-1: The secret 'vault:a/b#c' is unavailable after 3 attempts. "
                + "Check that the gateway may read /run/secret.");
    }

    @Test
    void listsSeveralMitigationsBelowTheMessage() {
        final ErrorMessage message = ErrorMessage.warning("W-DDC-2").message("Missing {{value}}.", (Object) null)
                .mitigation("Set it.").mitigation("Or remove {{flag}}.", true);
        assertThat(message).hasToString("W-DDC-2: Missing <null>.\nKnown mitigations:\n* Set it.\n* Or remove true.");
    }

    // [utest -> dsn~error-codes-with-mitigations~1]
    @Test
    void aMessageWithoutAMitigationHasNoText() {
        final ErrorMessage.Draft draft = ErrorMessage.failure("F-DDC-3").message("Stopped.");
        assertThatThrownBy(draft::toString).isInstanceOf(IllegalStateException.class).hasMessageContaining("F-DDC-3");
        assertThatThrownBy(() -> draft.mitigation(" ")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void refusesACodeOfAnotherKindOrShape() {
        assertThatThrownBy(() -> ErrorMessage.error("W-DDC-1")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ErrorMessage.warning("W-gw-1")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ErrorMessage.failure("F-DDC-0")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void refusesParametersThatDoNotMatchThePlaceholders() {
        final ErrorMessage.Start start = ErrorMessage.error("E-DDC-1");
        assertThatThrownBy(() -> start.message("{{a}} and {{b}}", 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> start.message("none", 1)).isInstanceOf(IllegalArgumentException.class);
    }
}
