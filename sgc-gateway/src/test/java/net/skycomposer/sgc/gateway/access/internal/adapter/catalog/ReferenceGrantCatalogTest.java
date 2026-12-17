package net.skycomposer.sgc.gateway.access.internal.adapter.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import net.skycomposer.sgc.database.spi.ProviderException;
import net.skycomposer.sgc.database.spi.ProviderSession;
import net.skycomposer.sgc.database.spi.SchemaGrants;
import net.skycomposer.sgc.database.spi.StructureCatalog;
import net.skycomposer.sgc.gateway.BufferedRegistrations;
import net.skycomposer.sgc.gateway.ReferenceCatalogs;

class ReferenceGrantCatalogTest {
    private final ReferenceCatalogs catalogs = mock(ReferenceCatalogs.class);
    private final BufferedRegistrations registrations = mock(BufferedRegistrations.class);
    private final ReferenceGrantCatalog catalog = new ReferenceGrantCatalog(this.catalogs, this.registrations);

    // [utest -> dsn~grant-snapshot-as-events~1]
    @Test
    void readsTheGrantsOfEachSchemaThroughTheCatalogLoginAndClosesItsSession() throws Exception {
        final StructureCatalog structures = mock(StructureCatalog.class);
        final ProviderSession session = mock(ProviderSession.class);
        final SchemaGrants bank = new SchemaGrants("bank", List.of(), Map.of());
        when(this.catalogs.open("rewind-bank"))
                .thenReturn(Optional.of(new ReferenceCatalogs.CatalogSession(structures, session)));
        when(structures.grants(session, "bank")).thenReturn(Optional.of(bank));
        when(structures.grants(session, "gone")).thenReturn(Optional.empty());
        assertThat(this.catalog.read("rewind-bank", Set.of("bank", "gone"))).containsExactly(Map.entry("bank", bank));
        assertThat(this.catalog.read("rewind-bank", "bank")).contains(bank);
        verify(session, times(2)).close();
    }

    @Test
    void aReferenceWithoutACatalogLoginCannotTellItsGrants() throws Exception {
        when(this.catalogs.open("rewind-bank")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> this.catalog.read("rewind-bank", Set.of("bank")))
                .isInstanceOf(ProviderException.class).hasMessageContaining("E-SGC-127");
    }

    @Test
    void theBufferedSchemasAreTheRegisteredOnes() {
        when(this.registrations.registered()).thenReturn(Map.of("rewind-bank", Set.of("bank")));
        assertThat(this.catalog.bufferedSchemas()).containsEntry("rewind-bank", Set.of("bank"));
    }
}
