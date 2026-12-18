package net.skycomposer.sgc.gateway.writeintake.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class AsynchronousOutcomeDeadlineTest {
    // [utest -> dsn~buffered-asynchronous-writes~1]
    @Test
    void showsADeadLetterPastItsDeadlineWithItsOwnErrorCode() {
        final KnownTransaction transaction = new KnownTransaction("rewind-bank", "transfers", 4, "tx-4",
                Optional.of("pay-4"), Optional.of("teller"));
        assertThat(AsynchronousOutcome.of(transaction, 4, Optional.of(new RecordedOutcome(List.of(),
                Optional.of("57014")))).errorCode()).contains("W-SGC-139");
        assertThat(AsynchronousOutcome.of(transaction, 4, Optional.of(new RecordedOutcome(List.of(),
                Optional.of("23505")))).errorCode()).contains("W-SGC-97");
    }
}
