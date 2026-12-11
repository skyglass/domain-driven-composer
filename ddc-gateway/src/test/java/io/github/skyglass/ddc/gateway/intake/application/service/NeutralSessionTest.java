package io.github.skyglass.ddc.gateway.intake.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import io.github.skyglass.ddc.database.spi.GatewayAnswer;
import io.github.skyglass.ddc.database.spi.MetadataQuery;
import io.github.skyglass.ddc.database.spi.ProviderException;
import io.github.skyglass.ddc.database.spi.ProviderSession;
import io.github.skyglass.ddc.database.spi.ResultColumn;
import io.github.skyglass.ddc.database.spi.ResultRows;
import io.github.skyglass.ddc.database.spi.SessionLease;
import io.github.skyglass.ddc.database.spi.StatementResult;
import io.github.skyglass.ddc.gateway.intake.domain.Refusal;

/** The handles, chunks, transactions, and end of a WebSocket session on a provider's session. */
class NeutralSessionTest {
    private static final List<ResultColumn> COLUMNS = List.of(new ResultColumn("id", "INTEGER", "int4", 10, 0,
            false));

    private final ProviderSession provider = mock(ProviderSession.class);
    private final SessionLease lease = mock(SessionLease.class);
    private final CompletableFuture<GatewayAnswer.Refused> leaseEnd = new CompletableFuture<>();
    private final CompletableFuture<String> tokenEnd = new CompletableFuture<>();
    private final NeutralSession session;

    NeutralSessionTest() {
        when(this.lease.end()).thenReturn(this.leaseEnd);
        this.session = new NeutralSession(this.provider, this.lease, this.tokenEnd);
    }

    @Test
    void answersAShortResultAtOnceAndClosesIt() throws ProviderException {
        final ResultRows rows = rows(List.of(List.of(1)));
        when(this.provider.execute("SELECT 1")).thenReturn(new StatementResult.Rows(rows));
        assertThat(this.session.execute("SELECT 1", 10)).isEqualTo(new NeutralResult.ResultSet(0, COLUMNS,
                List.of(List.of(1)), false));
        verify(rows).close();
    }

    // [utest -> dsn~autocommit-results-stream-with-a-cursor~1]
    @Test
    void releasesAnIdleResultOnlyInAutocommitAndOnlyWhileOneIsOpen() throws ProviderException {
        assertThat(this.session.releaseIdleResult(100)).isEqualTo(ProviderSession.IdleRelease.NOTHING_HELD);
        verify(this.provider, org.mockito.Mockito.never()).releaseIdleResult(100);
        final ResultRows rows = rows(List.of(List.of(1), List.of(2)), List.of(List.of(3)));
        when(this.provider.execute("SELECT id")).thenReturn(new StatementResult.Rows(rows));
        this.session.execute("SELECT id", 2);
        when(this.provider.releaseIdleResult(100)).thenReturn(ProviderSession.IdleRelease.CLOSED);
        assertThat(this.session.releaseIdleResult(100)).isEqualTo(ProviderSession.IdleRelease.CLOSED);
        this.session.setAttributes(Optional.of(false), Optional.empty(), Optional.empty());
        this.session.releaseIdleResult(200);
        verify(this.provider, org.mockito.Mockito.never()).releaseIdleResult(200);
    }

    @Test
    void keepsALongResultUnderAHandleUntilItsLastChunk() throws ProviderException {
        final ResultRows rows = rows(List.of(List.of(1), List.of(2)), List.of(List.of(3)));
        when(this.provider.execute("SELECT id")).thenReturn(new StatementResult.Rows(rows));
        final NeutralResult.ResultSet first = (NeutralResult.ResultSet) this.session.execute("SELECT id", 2);
        assertThat(first.more()).isTrue();
        assertThat(first.handle()).isPositive();
        assertThat(this.session.fetch(first.handle(), 2)).isEqualTo(new NeutralResult.ResultSet(0, COLUMNS,
                List.of(List.of(3)), false));
        verify(rows).close();
        assertThatThrownBy(() -> this.session.fetch(first.handle(), 2)).isInstanceOfSatisfying(
                ProviderException.class, refused -> assertThat(refused.sqlState()).isEqualTo("08P01"))
                .hasMessageStartingWith("E-GW-55: The session has no result of the handle " + first.handle());
    }

    @Test
    void fetchesAFullChunkAndKeepsTheHandle() throws ProviderException {
        final ResultRows rows = rows(List.of(List.of(1)), List.of(List.of(2)));
        when(this.provider.metadata(new MetadataQuery.Types())).thenReturn(rows);
        final NeutralResult.ResultSet first = this.session.metadata(new MetadataQuery.Types(), 1);
        assertThat(this.session.fetch(first.handle(), 1)).isEqualTo(new NeutralResult.ResultSet(first.handle(),
                COLUMNS, List.of(List.of(2)), true));
        this.session.closeResult(first.handle());
        verify(rows).close();
    }

    @Test
    void runsAPreparedStatementOnceOrAsABatch() throws ProviderException {
        final ProviderSession.PreparedStatement statement = mock(ProviderSession.PreparedStatement.class);
        when(this.provider.prepare("UPDATE t SET a = ?")).thenReturn(statement);
        when(statement.execute(List.of(1))).thenReturn(new StatementResult.UpdateCount(1));
        when(statement.executeBatch(List.of(List.of(1), List.of(2)))).thenReturn(new long[] { 1, 0 });
        final int handle = this.session.prepare("UPDATE t SET a = ?");
        assertThat(this.session.executePrepared(handle, List.of(List.of(1)), 10))
                .isEqualTo(new NeutralResult.RowCount(1));
        assertThat(this.session.executePrepared(handle, List.of(List.of(1), List.of(2)), 10))
                .isEqualTo(new NeutralResult.RowCounts(List.of(1L, 0L)));
        this.session.closePrepared(handle);
        verify(statement).close();
        assertThatThrownBy(() -> this.session.closePrepared(handle)).hasMessageContaining("prepared statement");
    }

    @Test
    void marksTheLeaseInATransactionOnlyWithoutAutocommit() throws ProviderException {
        when(this.provider.executeBatch(List.of("INSERT 1"))).thenReturn(new long[] { 1 });
        this.session.executeBatch(List.of("INSERT 1"));
        verify(this.lease, never()).inTransaction(true);
        this.session.setAttributes(Optional.of(false), Optional.empty(), Optional.empty());
        assertThat(this.session.executeBatch(List.of("INSERT 1"))).isEqualTo(new NeutralResult.RowCounts(
                List.of(1L)));
        verify(this.lease).inTransaction(true);
        this.session.commit();
        this.session.rollback();
        this.session.setAttributes(Optional.of(true), Optional.empty(), Optional.empty());
        verify(this.lease, times(3)).inTransaction(false);
    }

    @Test
    void endsTheTransactionOfTheLeaseAlsoWhenTheCommitFails() throws ProviderException {
        doThrow(new ProviderException("40001", "serialization failure", null)).when(this.provider).commit();
        assertThatThrownBy(this.session::commit).isInstanceOf(ProviderException.class);
        verify(this.lease).inTransaction(false);
    }

    @Test
    void setsTheSchemaBeforeTheAutocommitSoThatARollbackKeepsIt() throws ProviderException {
        when(this.provider.currentSchema()).thenReturn("accounts");
        this.session.setAttributes(Optional.of(false), Optional.of("accounts"), Optional.empty());
        final InOrder order = inOrder(this.provider);
        order.verify(this.provider).setCurrentSchema("accounts");
        order.verify(this.provider).setAutocommit(false);
        assertThat(this.session.attributes()).containsExactly(org.assertj.core.api.Assertions.entry("autocommit",
                false), org.assertj.core.api.Assertions.entry("currentSchema", "accounts"),
                org.assertj.core.api.Assertions.entry("readOnly", false));
    }

    @Test
    void makesTheSessionsTransactionsReadOnlyBeforeTheAutocommitChanges() throws ProviderException {
        this.session.setAttributes(Optional.of(false), Optional.empty(), Optional.of(true));
        final InOrder order = inOrder(this.provider);
        order.verify(this.provider).setReadOnly(true);
        order.verify(this.provider).setAutocommit(false);
        assertThat(this.session.attributes()).containsEntry("readOnly", true);
        doThrow(new ProviderException("0A000", "E-SPI-5: no read-only sessions", null)).when(this.provider)
                .setReadOnly(false);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> this.session.setAttributes(Optional.empty(),
                Optional.empty(), Optional.of(false))).hasMessageStartingWith("E-SPI-5");
        assertThat(this.session.attributes()).containsEntry("readOnly", true);
    }

    @Test
    void endsWhenTheLeaseOrTheTokenEnds() {
        this.leaseEnd.complete(new GatewayAnswer.Refused("57P01", "E-GW-42: drained"));
        assertThat(this.session.end()).isCompletedWithValue(new Refusal("57P01", "E-GW-42: drained"));
        final SessionLease other = mock(SessionLease.class);
        when(other.end()).thenReturn(new CompletableFuture<>());
        final CompletableFuture<String> token = new CompletableFuture<>();
        final NeutralSession tokenSession = new NeutralSession(this.provider, other, token);
        token.complete("E-GW-35: expired");
        assertThat(tokenSession.end()).isCompletedWithValue(new Refusal(NeutralSession.TOKEN_EXPIRED,
                "E-GW-35: expired"));
    }

    @Test
    void cancelsAndClosesTheProviderSessionThenTheLease() {
        this.session.cancel();
        verify(this.provider).cancel();
        this.session.close();
        final InOrder order = inOrder(this.provider, this.lease);
        order.verify(this.provider).close();
        order.verify(this.lease).close();
    }

    @Test
    void givesTheLeaseBackAlsoWhenTheProviderSessionFailsToClose() {
        doThrow(new IllegalStateException("broken")).when(this.provider).close();
        assertThatThrownBy(this.session::close).isInstanceOf(IllegalStateException.class);
        verify(this.lease).close();
    }

    private static ResultRows rows(final List<List<Object>> only) throws ProviderException {
        final ResultRows rows = mock(ResultRows.class);
        when(rows.columns()).thenReturn(COLUMNS);
        when(rows.fetch(anyInt())).thenReturn(only);
        return rows;
    }

    private static ResultRows rows(final List<List<Object>> first, final List<List<Object>> second)
            throws ProviderException {
        final ResultRows rows = rows(first);
        when(rows.fetch(anyInt())).thenReturn(first).thenReturn(second);
        return rows;
    }
}
