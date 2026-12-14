package io.github.skyglass.ddc.gateway.writeintake.application.service;

import java.util.Optional;

import org.springframework.stereotype.Service;

import io.github.skyglass.ddc.ddd.ApplicationService;
import io.github.skyglass.ddc.errors.ErrorMessage;
import io.github.skyglass.ddc.gateway.writeintake.application.port.BufferableSchemas;
import io.github.skyglass.ddc.gateway.writeintake.domain.IntakeRefusal;

/**
 * Takes a client's asynchronous writes into the gateway's write log (ADR-149): for now, it decides whether a schema
 * that the gateway has not buffered before may take them, before the gateway registers it.
 */
@ApplicationService
@Service
public class AsynchronousWriteAcceptorUseCase {
    private static final String CHECK = "registration";

    private final BufferableSchemas schemas;

    AsynchronousWriteAcceptorUseCase(final BufferableSchemas schemas) {
        this.schemas = schemas;
    }

    /**
     * @param reference the schema's reference
     * @param schema    a schema the gateway has not buffered before
     * @return why the schema may not take asynchronous writes; empty when the gateway may register it
     */
    public Optional<IntakeRefusal> registrationRefusal(final String reference, final String schema) {
        return switch (this.schemas.check(reference, schema)) {
            case BUFFERABLE -> Optional.empty();
            case NOT_BUFFERABLE -> Optional.of(new IntakeRefusal(CHECK, schema, "42501", ErrorMessage.error("E-DDC-98")
                    .message("The schema {{schema}} cannot take asynchronous writes: it does not exist, or the "
                            + "gateway's apply login may not write it.", schema)
                    .mitigation("Ask the DBA to create the schema and to grant the gateway's apply login the writes on "
                            + "its tables (the user guide's page \"Set up the database\"), or write synchronously.")
                    .toString()));
            case UNKNOWN -> Optional.of(new IntakeRefusal(CHECK, schema, "57P03", ErrorMessage.error("E-DDC-100")
                    .message("The gateway cannot check now whether the schema {{schema}} may take asynchronous "
                            + "writes.", schema)
                    .mitigation("Retry the transaction; if it keeps failing, ask the operator to check the reference's "
                            + "catalog login.").toString()));
        };
    }
}
