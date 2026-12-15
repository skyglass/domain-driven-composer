package net.skycomposer.sgc.gateway.writeintake.application.service;

import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;

import net.skycomposer.sgc.database.spi.SessionSearchPath;
import net.skycomposer.sgc.database.spi.StatementTooComplexException;
import net.skycomposer.sgc.database.spi.StructureReferences;
import net.skycomposer.sgc.ddd.ApplicationService;
import net.skycomposer.sgc.errors.ErrorMessage;
import net.skycomposer.sgc.gateway.writeintake.application.port.CatalogStructures;
import net.skycomposer.sgc.gateway.writeintake.application.port.IntakeRefusalCounter;
import net.skycomposer.sgc.gateway.writeintake.domain.IntakeRefusal;
import net.skycomposer.sgc.gateway.writeintake.domain.IntakeValidationDomainService;
import net.skycomposer.sgc.gateway.writeintake.domain.StructureView;

/**
 * Checks a write of a buffered schema before it is buffered ({@code uc~write-intake.intake-validator~1}): the intake
 * validation refuses what the database certainly refuses, after reading every name it refuses from the catalog once
 * more, so that a stale cache never refuses a write the database would take (ADR-208).
 */
@ApplicationService
@Service
public class IntakeValidatorUseCase {
    static final String NESTING = "nesting";
    private static final String TOO_COMPLEX = "54001";

    private final CatalogStructures structures;
    private final IntakeRefusalCounter counter;
    private final IntakeValidationDomainService validation = new IntakeValidationDomainService();

    IntakeValidatorUseCase(final CatalogStructures structures, final IntakeRefusalCounter counter) {
        this.structures = structures;
        this.counter = counter;
    }

    /**
     * @param reference  the reference the write goes to
     * @param references the names the write uses
     * @param searchPath the session's schema and search path
     * @return the refusal of the write; empty when it passes
     */
    public Optional<IntakeRefusal> validate(final String reference, final StructureReferences references,
            final SessionSearchPath searchPath) {
        if (references.target().isEmpty()) {
            return Optional.empty();
        }
        final StructureView cached = this.structures.view(reference);
        Optional<IntakeRefusal> refusal = this.validation.check(references, searchPath, cached);
        if (refusal.isPresent() && !this.structures.recentlyRefused(reference, refusal.get().name())) {
            refusal = this.validation.check(references, searchPath, this.structures.readAgain(cached));
            refusal.ifPresent(refused -> this.structures.refused(reference, refused.name()));
        }
        refusal.ifPresent(refused -> this.counter.count(refused.check()));
        return refusal;
    }

    /**
     * @param tooComplex the nesting the grammar refused
     * @return the refusal with the database's SQLSTATE {@code 54001}
     */
    // [impl -> dsn~statement-nesting-limit-before-parsing~1]
    public IntakeRefusal tooComplex(final StatementTooComplexException tooComplex) {
        this.counter.count(NESTING);
        return new IntakeRefusal(NESTING, "sgc.gateway.intake.max-expression-depth", TOO_COMPLEX,
                ErrorMessage.error("E-SGC-89")
                        .message("The statement is nested more than {{limit}} levels deep.",
                                String.valueOf(tooComplex.limit()))
                        .mitigation("Split the statement, or raise sgc.gateway.intake.max-expression-depth together "
                                + "with the gateway's thread stack size.")
                        .toString());
    }

    /**
     * @param reference the reference of the schemas
     * @param schemas   the schemas whose structure a statement changes
     */
    public void forget(final String reference, final Set<String> schemas) {
        this.structures.forget(reference, schemas);
    }
}
