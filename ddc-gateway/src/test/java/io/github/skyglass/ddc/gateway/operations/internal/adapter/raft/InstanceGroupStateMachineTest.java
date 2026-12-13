package io.github.skyglass.ddc.gateway.operations.internal.adapter.raft;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.apache.ratis.proto.RaftProtos.LogEntryProto;
import org.apache.ratis.proto.RaftProtos.RaftPeerRole;
import org.apache.ratis.proto.RaftProtos.StateMachineLogEntryProto;
import org.apache.ratis.server.raftlog.RaftLog;
import org.apache.ratis.statemachine.TransactionContext;
import org.apache.ratis.thirdparty.com.google.protobuf.ByteString;
import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.gateway.operations.domain.GroupEntry;

class InstanceGroupStateMachineTest {
    private final InstanceGroupPeers.RecordingApplier applier = new InstanceGroupPeers.RecordingApplier();
    private final InstanceGroupStateMachine machine = new InstanceGroupStateMachine(List.of(this.applier));

    private void apply(final long index, final String kind, final String key) {
        final byte[] data = EntryCodec.encode(new GroupEntry(kind, key, key.getBytes(StandardCharsets.UTF_8)));
        final LogEntryProto log = LogEntryProto.newBuilder().setTerm(2).setIndex(index)
                .setStateMachineLogEntry(StateMachineLogEntryProto.newBuilder().setLogData(ByteString.copyFrom(data)))
                .build();
        final TransactionContext transaction = TransactionContext.newBuilder().setServerRole(RaftPeerRole.FOLLOWER)
                .setStateMachine(this.machine).setLogEntry(log).build();
        final byte[] answer = this.machine.applyTransaction(transaction).join().getContent().toByteArray();
        assertThat(EntryCodec.committedTerm(answer)).isEqualTo(2);
    }

    // [utest -> dsn~raft-groups-coordinate-the-gateway~1]
    @Test
    void appliesAResentEntryOnce() {
        apply(1, InstanceGroupPeers.KIND, "a");
        apply(2, InstanceGroupPeers.KIND, "a");
        apply(3, InstanceGroupPeers.KIND, "b");
        assertThat(this.applier.keys()).containsExactly("a", "b");
        assertThat(this.machine.getLastAppliedTermIndex().getIndex()).isEqualTo(3);
    }

    @Test
    void takesNoSnapshotBeforeItAppliedAnEntry() throws IOException {
        assertThat(this.machine.takeSnapshot()).isEqualTo(RaftLog.INVALID_LOG_INDEX);
    }

    @Test
    void skipsAKindWithoutApplier() {
        apply(1, "unknown-kind", "a");
        assertThat(this.applier.keys()).isEmpty();
        assertThat(this.machine.getLastAppliedTermIndex().getIndex()).isEqualTo(1);
    }

    @Test
    void forgetsTheOldestKeysBeyondItsMemory() {
        for (int index = 0; index <= InstanceGroupStateMachine.REMEMBERED_KEYS; ++index) {
            apply(index + 1L, "unknown-kind", "key-" + index);
        }
        apply(InstanceGroupStateMachine.REMEMBERED_KEYS + 2L, InstanceGroupPeers.KIND, "key-0");
        assertThat(this.applier.keys()).containsExactly("key-0");
    }
}
