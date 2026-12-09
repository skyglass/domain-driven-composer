package io.github.skyglass.ddc.gateway.architecture;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;

/** The classes the architecture tests check, imported once per test JVM. */
final class ProductionClasses {
    /** The product's own package. */
    static final String PRODUCT = "io.github.skyglass.ddc";

    /**
     * Leaves out {@code ddc-test-support}: a test-scoped dependency of the fixtures, which never ships, so the rules of
     * production code do not apply to it (maintainer, 2026-12-08).
     */
    static final ImportOption NO_TEST_SUPPORT = location -> !location.contains("/io/github/skyglass/ddc/testsupport/");

    /**
     * Leaves out the code ANTLR generates from a grammar, a database plugin's (ADR-178) or the gateway's own (ADR-66),
     * which lives alone in a {@code grammar} package: its names and static fields are ANTLR's, not ours; the
     * hand-written code around it is checked like all other code (maintainer, 2026-12-09).
     */
    static final ImportOption NO_GENERATED_GRAMMAR = location -> !location.contains("/grammar/");

    /** Every production class of the product on the gateway's class path. */
    static final JavaClasses ALL = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS).withImportOption(NO_TEST_SUPPORT)
            .withImportOption(NO_GENERATED_GRAMMAR)
            .importPackages(PRODUCT);

    /** Every test class of the gateway module. */
    static final JavaClasses TESTS = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.ONLY_INCLUDE_TESTS).importPackages(PRODUCT);

    private ProductionClasses() {
    }
}
