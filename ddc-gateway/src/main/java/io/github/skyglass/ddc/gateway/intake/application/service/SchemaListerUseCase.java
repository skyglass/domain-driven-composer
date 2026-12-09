package io.github.skyglass.ddc.gateway.intake.application.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.skyglass.ddc.ddd.ApplicationService;
import io.github.skyglass.ddc.gateway.intake.application.port.SchemaConfigurations;
import io.github.skyglass.ddc.gateway.intake.domain.SchemaDeclaration;

/**
 * Lists the schemas' declarations for any logged-in client ({@code uc~statement-intake.schema-lister~1}, ADR-173):
 * nothing in them is secret.
 */
@ApplicationService
@Service
public class SchemaListerUseCase {
    private final SchemaConfigurations configurations;

    /** @param configurations the declarations in the configuration database */
    public SchemaListerUseCase(final SchemaConfigurations configurations) {
        this.configurations = configurations;
    }

    /** @return every declaration, by schema name */
    @Transactional(readOnly = true)
    public List<SchemaDeclaration> list() {
        return this.configurations.all();
    }
}
