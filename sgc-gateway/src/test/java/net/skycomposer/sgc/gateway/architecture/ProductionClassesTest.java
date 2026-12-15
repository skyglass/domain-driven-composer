package net.skycomposer.sgc.gateway.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClass;
import org.junit.jupiter.api.Test;

class ProductionClassesTest {

    @Test
    void checksTheProductButNotTheTestSupport() {
        assertThat(ProductionClasses.ALL.stream().map(JavaClass::getPackageName))
                .anyMatch(name -> name.startsWith("net.skycomposer.sgc.gateway"))
                .noneMatch(name -> name.startsWith("net.skycomposer.sgc.testsupport"));
    }

    @Test
    void leavesOutTheGeneratedGrammarsButChecksTheHandWrittenCodeAroundThem() {
        assertThat(ProductionClasses.ALL.stream().map(JavaClass::getName))
                .contains("net.skycomposer.sgc.gateway.intake.internal.adapter.antlr.AntlrGatewayStatementParser")
                .noneMatch(name -> name.endsWith("GatewayStatementsLexer"))
                .noneMatch(name -> name.endsWith("PostgresqlStatementLexer"));
    }
}
