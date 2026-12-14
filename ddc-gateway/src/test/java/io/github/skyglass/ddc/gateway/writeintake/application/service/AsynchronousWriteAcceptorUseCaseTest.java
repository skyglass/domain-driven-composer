package io.github.skyglass.ddc.gateway.writeintake.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.gateway.writeintake.domain.Bufferability;

class AsynchronousWriteAcceptorUseCaseTest {

    @Test
    void aBufferableSchemaMayBeRegistered() {
        assertThat(new AsynchronousWriteAcceptorUseCase((reference, schema) -> Bufferability.BUFFERABLE)
                .registrationRefusal("rewind-bank", "transfers")).isEmpty();
    }

    @Test
    void aSchemaThatIsMissingOrNotGrantedIsRefusedLikeAMissingPrivilege() {
        assertThat(new AsynchronousWriteAcceptorUseCase((reference, schema) -> Bufferability.NOT_BUFFERABLE)
                .registrationRefusal("rewind-bank", "archive")).hasValueSatisfying(refusal -> {
                    assertThat(refusal.sqlState()).isEqualTo("42501");
                    assertThat(refusal.message()).startsWith("E-DDC-98").contains("archive", "apply login");
                });
    }

    @Test
    void aCatalogThatCannotAnswerAsksForARetry() {
        assertThat(new AsynchronousWriteAcceptorUseCase((reference, schema) -> Bufferability.UNKNOWN)
                .registrationRefusal("rewind-bank", "archive")).hasValueSatisfying(refusal -> {
                    assertThat(refusal.sqlState()).isEqualTo("57P03");
                    assertThat(refusal.message()).startsWith("E-DDC-100").contains("Retry");
                });
    }
}
