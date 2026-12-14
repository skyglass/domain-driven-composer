package io.github.skyglass.ddc.gateway.writeintake.internal.adapter.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import io.github.skyglass.ddc.database.spi.ProviderException;
import io.github.skyglass.ddc.database.spi.ProviderSession;
import io.github.skyglass.ddc.database.spi.StructureCatalog;
import io.github.skyglass.ddc.gateway.ReferenceCatalogs;
import io.github.skyglass.ddc.gateway.writeintake.domain.Bufferability;

class CatalogBufferableSchemasTest {
    private final StructureCatalog catalog = mock(StructureCatalog.class);
    private final ProviderSession session = mock(ProviderSession.class);
    private final MockEnvironment environment = new MockEnvironment()
            .withProperty("ddc.gateway.references.rewind-bank.apply-user", "ddc_apply");
    private Optional<ReferenceCatalogs.CatalogSession> open = Optional.of(new ReferenceCatalogs.CatalogSession(
            this.catalog, this.session));
    private ProviderException failure;

    private final ReferenceCatalogs catalogs = new ReferenceCatalogs() {
        @Override
        public Optional<CatalogSession> open(final String reference) throws ProviderException {
            if (CatalogBufferableSchemasTest.this.failure != null) {
                throw CatalogBufferableSchemasTest.this.failure;
            }
            return CatalogBufferableSchemasTest.this.open;
        }

        @Override
        public List<String> references() {
            return List.of("rewind-bank");
        }
    };
    private final CatalogBufferableSchemas schemas = new CatalogBufferableSchemas(this.catalogs, this.environment);

    @Test
    void anExistingSchemaThatTheApplyLoginMayWriteIsBufferableAndTheSessionIsClosed() throws Exception {
        when(this.catalog.schemaExists(this.session, "transfers")).thenReturn(true);
        when(this.catalog.mayWrite(this.session, "ddc_apply", "transfers")).thenReturn(true);
        assertThat(this.schemas.check("rewind-bank", "transfers")).isEqualTo(Bufferability.BUFFERABLE);
        verify(this.session).close();
    }

    @Test
    void aMissingSchemaOrAMissingGrantIsNotBufferable() throws Exception {
        when(this.catalog.schemaExists(this.session, "transfers")).thenReturn(true);
        assertThat(this.schemas.check("rewind-bank", "transfers")).isEqualTo(Bufferability.NOT_BUFFERABLE);
        assertThat(this.schemas.check("rewind-bank", "archive")).isEqualTo(Bufferability.NOT_BUFFERABLE);
    }

    @Test
    void aReferenceWithoutAnApplyLoginBuffersNothing() {
        assertThat(this.schemas.check("other", "transfers")).isEqualTo(Bufferability.NOT_BUFFERABLE);
    }

    @Test
    void aCatalogThatCannotAnswerIsUnknown() throws Exception {
        this.open = Optional.empty();
        assertThat(this.schemas.check("rewind-bank", "transfers")).isEqualTo(Bufferability.UNKNOWN);
        this.open = Optional.of(new ReferenceCatalogs.CatalogSession(this.catalog, this.session));
        when(this.catalog.schemaExists(this.session, "transfers")).thenThrow(new ProviderException("08006", "gone", null));
        assertThat(this.schemas.check("rewind-bank", "transfers")).isEqualTo(Bufferability.UNKNOWN);
        this.failure = new ProviderException("08006", "down", null);
        assertThat(this.schemas.check("rewind-bank", "transfers")).isEqualTo(Bufferability.UNKNOWN);
    }
}
