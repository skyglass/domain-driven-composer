package net.skycomposer.sgc.gateway.intake.internal.adapter.postgresql;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

import net.skycomposer.sgc.gateway.intake.application.port.SchemaConfigurations;

class PassThroughDeclarationsRemovalTest {
    private final SchemaConfigurations configurations = mock(SchemaConfigurations.class);

    // [utest -> dsn~schemas-declared-only-with-sql~1]
    @Test
    void removesThePassThroughDeclarationsOfAnOlderReleaseAtEveryStart() {
        when(this.configurations.removePassThroughDeclarations(PassThroughDeclarationsRemoval.REMOVED_BY))
                .thenReturn(2, 0);
        final PassThroughDeclarationsRemoval removal = new PassThroughDeclarationsRemoval(this.configurations);
        removal.run(null);
        removal.run(null);
        verify(this.configurations, times(2)).removePassThroughDeclarations("gateway start");
    }
}
