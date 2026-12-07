package io.github.skyglass.ddc.gateway.architecture;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;

/** The classes the architecture tests check, imported once per test JVM. */
final class ProductionClasses {
    /** The product's own package. */
    static final String PRODUCT = "io.github.skyglass.ddc";

    /** Every production class of the product on the gateway's class path. */
    static final JavaClasses ALL = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS).importPackages(PRODUCT);

    /** Every test class of the gateway module. */
    static final JavaClasses TESTS = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.ONLY_INCLUDE_TESTS).importPackages(PRODUCT);

    private ProductionClasses() {
    }
}
