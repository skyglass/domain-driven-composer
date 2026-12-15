package net.skycomposer.sgc.gateway.writeintake.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import net.skycomposer.sgc.gateway.writeintake.domain.Bufferability;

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
                    assertThat(refusal.message()).startsWith("E-SGC-98").contains("archive", "apply login");
                });
    }

    @Test
    void aCatalogThatCannotAnswerAsksForARetry() {
        assertThat(new AsynchronousWriteAcceptorUseCase((reference, schema) -> Bufferability.UNKNOWN)
                .registrationRefusal("rewind-bank", "archive")).hasValueSatisfying(refusal -> {
                    assertThat(refusal.sqlState()).isEqualTo("57P03");
                    assertThat(refusal.message()).startsWith("E-SGC-100").contains("Retry");
                });
    }
}
