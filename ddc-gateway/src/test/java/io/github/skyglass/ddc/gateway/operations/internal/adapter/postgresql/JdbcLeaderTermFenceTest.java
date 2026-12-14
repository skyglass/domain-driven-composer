package io.github.skyglass.ddc.gateway.operations.internal.adapter.postgresql;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.simple.JdbcClient;

import io.github.skyglass.ddc.gateway.operations.application.port.InstanceGroup;

class JdbcLeaderTermFenceTest {
    private final JdbcClient jdbc = mock(JdbcClient.class, RETURNS_DEEP_STUBS);
    @SuppressWarnings("unchecked")
    private final ObjectProvider<InstanceGroup> provider = mock(ObjectProvider.class);

    // [utest -> dsn~restart-only-when-the-previous-execution-cannot-act~1]
    @Test
    void admitsTheCurrentTermAndRefusesAnEarlierOne() {
        final InstanceGroup group = mock(InstanceGroup.class, RETURNS_DEEP_STUBS);
        when(group.status().term()).thenReturn(4L);
        when(this.provider.getIfAvailable()).thenReturn(group);
        when(this.jdbc.sql(anyString()).param("term", 4L).update()).thenReturn(1);
        final JdbcLeaderTermFence fence = new JdbcLeaderTermFence(this.jdbc, this.provider);
        assertThatCode(fence::admit).doesNotThrowAnyException();

        when(this.jdbc.sql(anyString()).param("term", 4L).update()).thenReturn(0);
        when(this.jdbc.sql(anyString()).query(Long.class).list()).thenReturn(java.util.List.of(7L));
        assertThatThrownBy(fence::admit).hasMessageContaining("E-DDC-65").hasMessageContaining("term 4")
                .hasMessageContaining("term 7");
    }

    // [utest -> dsn~restart-only-when-the-previous-execution-cannot-act~1]
    @Test
    void writesWithTermZeroWithoutAnInstanceGroup() {
        when(this.jdbc.sql(anyString()).param("term", 0L).update()).thenReturn(1);
        new JdbcLeaderTermFence(this.jdbc, this.provider).admit();
        verify(this.provider).getIfAvailable();
    }
}
