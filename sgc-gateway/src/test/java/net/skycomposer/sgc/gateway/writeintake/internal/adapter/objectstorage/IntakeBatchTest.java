package net.skycomposer.sgc.gateway.writeintake.internal.adapter.objectstorage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import net.skycomposer.sgc.gateway.writeintake.domain.AsynchronousTransaction;

class IntakeBatchTest {
    static AsynchronousTransaction transaction(final String schema, final String key) {
        return new AsynchronousTransaction("rewind-bank", schema,
                List.of(new AsynchronousTransaction.Write("INSERT INTO transfer (id, amount) VALUES ($1, $2)",
                        Arrays.asList("7", null)), new AsynchronousTransaction.Write("DELETE FROM transfer WHERE id = 1")),
                Optional.ofNullable(key), "transfers, public", "teller");
    }

    private static IntakeBatch batch() {
        return new IntakeBatch("intake/gw-1/1/1", List.of(new IntakeBatch.Logged("t-1", transaction("transfers", "pay-1")),
                new IntakeBatch.Logged("t-2", transaction("cards", null))));
    }

    // [utest -> dsn~buffered-asynchronous-writes~1]
    @Test
    void keepsEveryTransactionWithItsWritesParametersKeyAndSearchPathInItsObject() {
        final IntakeBatch batch = batch();
        assertThat(IntakeBatch.readContent(batch.objectKey(), batch.content())).isEqualTo(batch);
    }

    @Test
    void commitsOnlyTheObjectKeyAndEachTransactionsIdSchemaAndKey() {
        final IntakeBatch batch = batch();
        final byte[] metadata = batch.metadata();
        assertThat(IntakeBatch.readMetadata(metadata)).isEqualTo(new IntakeBatch.Metadata("intake/gw-1/1/1",
                List.of(new IntakeBatch.Entry("t-1", "rewind-bank", "transfers", Optional.of("pay-1"),
                        Optional.of(transaction("transfers", "pay-1").digest()), Optional.of("teller")),
                        new IntakeBatch.Entry("t-2", "rewind-bank", "cards", Optional.empty(), Optional.empty(),
                                Optional.of("teller")))));
        assertThat(metadata).hasSize(IntakeBatch.metadataBytes(batch.objectKey())
                + batch.transactions().stream().mapToInt(IntakeBatch.Logged::metadataBytes).sum());
    }

    // [utest -> dsn~buffered-asynchronous-writes~1]
    @Test
    void readsTheMetadataOfBatchesWrittenBeforeDigestsWereKept() {
        final byte[] older = IntakeBatch.write(out -> {
            out.writeInt(1);
            IntakeBatch.writeText(out, "intake/gw-1/0/1");
            out.writeInt(1);
            IntakeBatch.writeText(out, "t-0");
            IntakeBatch.writeText(out, "rewind-bank");
            IntakeBatch.writeText(out, "transfers");
            IntakeBatch.writeOptional(out, "pay-0");
        });
        assertThat(IntakeBatch.readMetadata(older).transactions()).containsExactly(
                new IntakeBatch.Entry("t-0", "rewind-bank", "transfers", Optional.of("pay-0"), Optional.empty()));
    }

    @Test
    void refusesATruncatedBatch() {
        final byte[] content = batch().content();
        assertThatThrownBy(() -> IntakeBatch.readContent("intake/gw-1/1/1", Arrays.copyOf(content, content.length - 3)))
                .hasMessageContaining("E-SGC-103");
        final byte[] metadata = batch().metadata();
        assertThatThrownBy(() -> IntakeBatch.readMetadata(Arrays.copyOf(metadata, metadata.length + 1)))
                .hasMessageContaining("E-SGC-103");
    }

    @Test
    void refusesAnUnknownFormat() {
        assertThatThrownBy(() -> IntakeBatch.readMetadata(new byte[] { 0, 0, 0, 9 })).hasMessageContaining("E-SGC-103");
        assertThatThrownBy(() -> IntakeBatch.readContent("k", new byte[] { 0, 0, 0, 9 }))
                .hasMessageContaining("E-SGC-103");
    }
}
