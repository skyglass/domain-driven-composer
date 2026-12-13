package io.github.skyglass.ddc.gateway.operations.internal.adapter.raft;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import org.apache.ratis.proto.RaftProtos.LogEntryProto;
import org.apache.ratis.protocol.Message;
import org.apache.ratis.protocol.RaftGroupId;
import org.apache.ratis.server.RaftServer;
import org.apache.ratis.server.protocol.TermIndex;
import org.apache.ratis.server.raftlog.RaftLog;
import org.apache.ratis.server.storage.FileInfo;
import org.apache.ratis.server.storage.RaftStorage;
import org.apache.ratis.statemachine.SnapshotInfo;
import org.apache.ratis.statemachine.StateMachineStorage;
import org.apache.ratis.statemachine.TransactionContext;
import org.apache.ratis.statemachine.impl.BaseStateMachine;
import org.apache.ratis.statemachine.impl.SimpleStateMachineStorage;
import org.apache.ratis.statemachine.impl.SingleFileSnapshotInfo;
import org.apache.ratis.thirdparty.com.google.protobuf.ByteString;
import org.apache.ratis.util.MD5FileUtil;

import io.github.skyglass.ddc.gateway.operations.application.port.EntryApplier;
import io.github.skyglass.ddc.gateway.operations.domain.GroupEntry;

/**
 * Applies the instance group's committed entries on every peer (ADR-196): in index order, each idempotency key once, to
 * the applier of the entry's kind; its snapshot holds every applier's state and the keys it remembers, so a restarted
 * peer restores them and applies only the entries after it.
 */
final class InstanceGroupStateMachine extends BaseStateMachine {
    /** How many idempotency keys a peer remembers to apply a resent entry once. */
    static final int REMEMBERED_KEYS = 100_000;
    private static final int SNAPSHOT_FORMAT = 1;

    private final Map<String, EntryApplier> appliers = new LinkedHashMap<>();
    private final List<Consumer<Boolean>> leadershipObservers = new CopyOnWriteArrayList<>();
    private volatile boolean leaderReady;
    private final SimpleStateMachineStorage storage = new SimpleStateMachineStorage();
    private final Set<String> keys = new HashSet<>();
    private final Deque<String> keyOrder = new ArrayDeque<>();

    /** @param appliers the appliers, one per kind */
    InstanceGroupStateMachine(final List<EntryApplier> appliers) {
        for (final EntryApplier applier : appliers) {
            this.appliers.put(applier.kind(), applier);
        }
    }

    @Override
    public void initialize(final RaftServer server, final RaftGroupId groupId, final RaftStorage raftStorage)
            throws IOException {
        super.initialize(server, groupId, raftStorage);
        this.storage.init(raftStorage);
        load(this.storage.loadLatestSnapshot());
    }

    @Override
    public void reinitialize() throws IOException {
        load(this.storage.loadLatestSnapshot());
    }

    @Override
    public SnapshotInfo getLatestSnapshot() {
        return this.storage.getLatestSnapshot();
    }

    @Override
    public StateMachineStorage getStateMachineStorage() {
        return this.storage;
    }

    /** @param observer told at once, and at every change, whether this peer is the leader and ready to lead */
    void observeLeadership(final Consumer<Boolean> observer) {
        this.leadershipObservers.add(observer);
        observer.accept(this.leaderReady);
    }

    // [impl -> dsn~raft-groups-coordinate-the-gateway~1]
    @Override
    public void notifyLeaderReady() {
        leadershipChanged(true);
    }

    @Override
    public void notifyNotLeader(final Collection<TransactionContext> pendingEntries) {
        leadershipChanged(false);
    }

    /** This peer stops: it leads no more. */
    void leadershipEnded() {
        leadershipChanged(false);
    }

    private void leadershipChanged(final boolean leader) {
        this.leaderReady = leader;
        this.leadershipObservers.forEach(observer -> observer.accept(leader));
    }

    // [impl -> dsn~raft-groups-coordinate-the-gateway~1]
    @Override
    public synchronized CompletableFuture<Message> applyTransaction(final TransactionContext transaction) {
        final LogEntryProto log = transaction.getLogEntry();
        final GroupEntry entry = EntryCodec.decode(log.getStateMachineLogEntry().getLogData().toByteArray());
        if (remember(entry.idempotencyKey())) {
            final EntryApplier applier = this.appliers.get(entry.kind());
            if (applier != null) {
                applier.apply(log.getIndex(), entry);
            }
        }
        updateLastAppliedTermIndex(log.getTerm(), log.getIndex());
        return CompletableFuture.completedFuture(Message.valueOf(ByteString.copyFrom(EntryCodec.committed(log.getTerm()))));
    }

    private boolean remember(final String key) {
        if (!this.keys.add(key)) {
            return false;
        }
        this.keyOrder.addLast(key);
        if (this.keyOrder.size() > REMEMBERED_KEYS) {
            this.keys.remove(this.keyOrder.removeFirst());
        }
        return true;
    }

    @Override
    public synchronized long takeSnapshot() throws IOException {
        final TermIndex last = getLastAppliedTermIndex();
        if (last == null || last.getIndex() < 0) {
            return RaftLog.INVALID_LOG_INDEX;
        }
        final File file = this.storage.getSnapshotFile(last.getTerm(), last.getIndex());
        final File temporary = new File(file.getParentFile(), file.getName() + ".tmp");
        Files.write(temporary.toPath(), encodeSnapshot(last));
        Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING);
        final var digest = MD5FileUtil.computeAndSaveMd5ForFile(file);
        this.storage.updateLatestSnapshot(new SingleFileSnapshotInfo(new FileInfo(file.toPath(), digest), last));
        return last.getIndex();
    }

    private byte[] encodeSnapshot(final TermIndex last) throws IOException {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(SNAPSHOT_FORMAT);
            out.writeLong(last.getTerm());
            out.writeLong(last.getIndex());
            out.writeInt(this.keyOrder.size());
            for (final String key : this.keyOrder) {
                out.writeUTF(key);
            }
            out.writeInt(this.appliers.size());
            for (final EntryApplier applier : this.appliers.values()) {
                out.writeUTF(applier.kind());
                final byte[] state = applier.snapshot();
                out.writeInt(state.length);
                out.write(state);
            }
        }
        return bytes.toByteArray();
    }

    private synchronized void load(final SingleFileSnapshotInfo snapshot) throws IOException {
        if (snapshot == null) {
            return;
        }
        final File file = snapshot.getFile().getPath().toFile();
        if (snapshot.hasMd5()) {
            MD5FileUtil.verifySavedMD5(file, snapshot.getFile().getFileDigest());
        }
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(Files.readAllBytes(file.toPath())))) {
            if (in.readInt() != SNAPSHOT_FORMAT) {
                throw new IOException("unknown snapshot format in " + file);
            }
            final long term = in.readLong();
            final long index = in.readLong();
            this.keys.clear();
            this.keyOrder.clear();
            for (int remaining = in.readInt(); remaining > 0; --remaining) {
                remember(in.readUTF());
            }
            for (int remaining = in.readInt(); remaining > 0; --remaining) {
                final String kind = in.readUTF();
                final byte[] state = in.readNBytes(in.readInt());
                final EntryApplier applier = this.appliers.get(kind);
                if (applier != null) {
                    applier.restore(state);
                }
            }
            setLastAppliedTermIndex(TermIndex.valueOf(term, index));
        }
    }
}
