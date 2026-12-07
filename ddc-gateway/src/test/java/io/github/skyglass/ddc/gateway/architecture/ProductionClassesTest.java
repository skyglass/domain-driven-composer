package io.github.skyglass.ddc.gateway.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClass;
import org.junit.jupiter.api.Test;

class ProductionClassesTest {

    @Test
    void checksTheProductButNotTheTestSupport() {
        assertThat(ProductionClasses.ALL.stream().map(JavaClass::getPackageName))
                .anyMatch(name -> name.startsWith("io.github.skyglass.ddc.gateway"))
                .noneMatch(name -> name.startsWith("io.github.skyglass.ddc.testsupport"));
    }
}
