package net.skycomposer.sgc.gateway.writeintake.domain;

import java.util.Optional;

import org.jmolecules.ddd.annotation.Service;

import net.skycomposer.sgc.database.spi.StatementAnalysis;
import net.skycomposer.sgc.errors.ErrorMessage;

/**
 * Decides whether intake can take a write asynchronously by its form: a write whose answer is its row count alone, which
 * the apply runs later as it was sent (`dom~asynchronous-write-acceptance~1`).
 */
@Service
public class AsynchronousWriteAcceptanceDomainService {
    static final String NOT_ASYNCHRONOUS = "not-asynchronous";
    private static final String FEATURE_NOT_SUPPORTED = "0A000";

    /**
     * @param analysis the write's analysis
     * @return the refusal of a statement that is not one `INSERT` of a `VALUES` list, `UPDATE`, `DELETE`, or
     *         `MERGE` without `RETURNING`; empty when it may be taken asynchronously
     */
    // [impl -> dsn~buffered-asynchronous-writes~1]
    public Optional<IntakeRefusal> refusal(final StatementAnalysis analysis) {
        if (analysis.plainWrite()) {
            return Optional.empty();
        }
        return Optional.of(new IntakeRefusal(NOT_ASYNCHRONOUS, "", FEATURE_NOT_SUPPORTED, ErrorMessage.error("E-SGC-93")
                .message("The statement cannot be taken asynchronously: only one INSERT of a VALUES list, UPDATE, "
                        + "DELETE, or MERGE without RETURNING can.")
                .mitigation("Send it synchronously, without the marker /* sgc: async */ or the setting "
                        + "sgc.write_mode = 'async'.")
                .toString()));
    }
}
