package net.skycomposer.sgc.gateway.access.internal.adapter.instancegroup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import net.skycomposer.sgc.database.spi.SchemaGrants;
import net.skycomposer.sgc.gateway.InstanceGroupEntries;
import net.skycomposer.sgc.gateway.InstanceGroupEntryApplier;
import net.skycomposer.sgc.gateway.access.domain.GrantSnapshot;

class InstanceGroupGrantSnapshotsTest {
    private static final Instant READ = Instant.parse("2026-12-17T10:00:00Z");
    private static final SchemaGrants BANK = new SchemaGrants("bank",
            List.of(new SchemaGrants.Table("payment", List.of("id", "amount"), true, Map.of("id", "bank.payment_id_seq"))),
            Map.of("teller", new SchemaGrants.RoleGrants(Map.of("payment", new SchemaGrants.TablePrivileges(
                    Set.of("id"), Set.of("id", "amount"), Set.of("amount"), true, false)),
                    Set.of("bank.payment_id_seq"))));

    // [utest -> dsn~grant-snapshot-as-events~1]
    @Test
    void withoutAnInstanceGroupItAppliesItsOwnEntries() {
        final InstanceGroupGrantSnapshots snapshots = new InstanceGroupGrantSnapshots(() -> null);
        assertThat(snapshots.snapshot("rewind-bank", "bank")).isEmpty();
        snapshots.recordGrants("rewind-bank", BANK, READ);
        assertThat(snapshots.snapshot("rewind-bank", "bank")).contains(new GrantSnapshot(BANK, READ));
        snapshots.refreshed("rewind-bank", Set.of("bank"), READ.plusSeconds(10));
        assertThat(snapshots.snapshot("rewind-bank", "bank")).contains(new GrantSnapshot(BANK, READ.plusSeconds(10)));
        snapshots.refreshed("rewind-bank", Set.of("other"), READ.plusSeconds(20));
        assertThat(snapshots.snapshot("rewind-bank", "bank").orElseThrow().refreshed()).isEqualTo(READ);
    }

    // [utest -> dsn~grant-snapshot-as-events~1]
    @Test
    void proposesEachEntryToTheGroupWhichEveryPeerApplies() {
        final InstanceGroupEntries group = mock(InstanceGroupEntries.class);
        when(group.propose(anyString(), anyString(), any())).thenReturn(CompletableFuture.completedFuture(3L));
        final InstanceGroupGrantSnapshots leader = new InstanceGroupGrantSnapshots(() -> group);
        leader.recordGrants("rewind-bank", BANK, READ);
        leader.refreshed("rewind-bank", Set.of("bank"), READ.plusSeconds(5));
        final ArgumentCaptor<byte[]> grants = ArgumentCaptor.forClass(byte[].class);
        final ArgumentCaptor<byte[]> refresh = ArgumentCaptor.forClass(byte[].class);
        verify(group).propose(eq("grant-snapshot"), eq("grant-snapshot/rewind-bank/bank/" + READ.toEpochMilli()),
                grants.capture());
        verify(group).propose(eq("grant-snapshot-refreshed"), anyString(), refresh.capture());
        assertThat(leader.snapshot("rewind-bank", "bank")).isEmpty();

        final InstanceGroupGrantSnapshots peer = new InstanceGroupGrantSnapshots(() -> null);
        peer.apply(1, grants.getValue());
        peer.refreshes().apply(2, refresh.getValue());
        assertThat(peer.snapshot("rewind-bank", "bank")).contains(new GrantSnapshot(BANK, READ.plusSeconds(5)));
        assertThat(peer.kind()).isEqualTo("grant-snapshot");
        assertThat(peer.refreshes().kind()).isEqualTo("grant-snapshot-refreshed");
    }

    @Test
    void aProposalTheGroupDoesNotCommitIsOnlyLogged() {
        final InstanceGroupEntries group = mock(InstanceGroupEntries.class);
        when(group.propose(anyString(), anyString(), any()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("E-SGC-60: no majority")));
        final InstanceGroupGrantSnapshots snapshots = new InstanceGroupGrantSnapshots(() -> group);
        snapshots.recordGrants("rewind-bank", BANK, READ);
        assertThat(snapshots.snapshot("rewind-bank", "bank")).isEmpty();
    }

    // [utest -> dsn~grant-snapshot-as-events~1]
    @Test
    void anOlderEntryNeverReplacesANewerOne() {
        final InstanceGroupGrantSnapshots snapshots = new InstanceGroupGrantSnapshots(() -> null);
        final SchemaGrants empty = new SchemaGrants("bank", List.of(), Map.of());
        snapshots.recordGrants("rewind-bank", BANK, READ.plusSeconds(5));
        snapshots.recordGrants("rewind-bank", empty, READ);
        snapshots.refreshed("rewind-bank", Set.of("bank"), READ.plusSeconds(9));
        snapshots.refreshed("rewind-bank", Set.of("bank"), READ.plusSeconds(7));
        assertThat(snapshots.snapshot("rewind-bank", "bank")).contains(new GrantSnapshot(BANK, READ.plusSeconds(9)));
    }

    // [utest -> dsn~grant-snapshot-as-events~1]
    @Test
    void aRestartRestoresBothKindsFromTheirSnapshots() {
        final InstanceGroupGrantSnapshots before = new InstanceGroupGrantSnapshots(() -> null);
        before.recordGrants("rewind-bank", BANK, READ);
        before.refreshed("rewind-bank", Set.of("bank"), READ.plusSeconds(5));
        final InstanceGroupGrantSnapshots after = new InstanceGroupGrantSnapshots(() -> null);
        after.restore(before.snapshot());
        after.refreshes().restore(before.refreshes().snapshot());
        assertThat(after.snapshot("rewind-bank", "bank")).contains(new GrantSnapshot(BANK, READ.plusSeconds(5)));
        after.restore(new byte[0]);
        after.refreshes().restore(new byte[0]);
        assertThat(after.snapshot("rewind-bank", "bank")).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void theConfigurationAsksForTheGroupLazilyAndRegistersBothAppliers() {
        final ObjectProvider<InstanceGroupEntries> group = mock(ObjectProvider.class);
        final GrantSnapshotConfiguration configuration = new GrantSnapshotConfiguration();
        final InstanceGroupGrantSnapshots snapshots = configuration.instanceGroupGrantSnapshots(group);
        final InstanceGroupEntryApplier refreshes = configuration.grantSnapshotRefreshes(snapshots);
        snapshots.recordGrants("rewind-bank", BANK, READ);
        verify(group).getIfAvailable();
        assertThat(refreshes.kind()).isEqualTo("grant-snapshot-refreshed");
        assertThat(snapshots.snapshot("rewind-bank", "bank")).isPresent();
    }
}
