package io.github.skyglass.ddc.gateway.intake.internal.adapter.antlr;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.skyglass.ddc.gateway.intake.domain.GatewayStatement;

class AntlrGatewayStatementParserTest {
    private final AntlrGatewayStatementParser parser = new AntlrGatewayStatementParser();

    // [utest -> dsn~antlr-grammar-for-extension-statements~1]
    @Test
    void parsesADeclarationWithItsDatabaseAndReference() {
        assertThat(this.parser.parse("create gateway schema Accounts using PostgreSQL at \"rewind-bank\";"))
                .contains(new GatewayStatement.Declare("accounts", Optional.of("postgresql"),
                        Optional.of("rewind-bank")));
    }

    // [utest -> dsn~antlr-grammar-for-extension-statements~1]
    @Test
    void keepsAQuotedNameAsWrittenWithItsDoubledQuotes() {
        assertThat(this.parser.parse("CREATE GATEWAY SCHEMA \"Odd \"\"Name\"\"\""))
                .contains(new GatewayStatement.Declare("Odd \"Name\"", Optional.empty(), Optional.empty()));
    }

    // [utest -> dsn~antlr-grammar-for-extension-statements~1]
    @Test
    void parsesTheEndOfADeclarationAndTheListAfterComments() {
        assertThat(this.parser.parse("-- end it\nDROP GATEWAY SCHEMA accounts"))
                .contains(new GatewayStatement.EndDeclaration("accounts"));
        assertThat(this.parser.parse("/* list */ SHOW  GATEWAY\n SCHEMAS"))
                .contains(new GatewayStatement.ListDeclarations());
    }

    // [utest -> dsn~antlr-grammar-for-extension-statements~1]
    @ParameterizedTest
    @ValueSource(strings = { "SELECT 1", "CREATE SCHEMA accounts", "SHOW search_path", "CREATE GATEWAY SCHEMA",
            "CREATE GATEWAY SCHEMA a; SELECT 1", "DROP GATEWAY SCHEMA rewind-bank", "SHOW GATEWAY SCHEMA x",
            "CREATE GATEWAY SCHEMA \"\"" })
    void leavesAnyOtherStatementToTheDatabase(final String statement) {
        assertThat(this.parser.parse(statement)).isEmpty();
    }

    @Test
    void looksAtTheFirstWordsOnlyBeforeItParses() {
        assertThat(this.parser.mayBeGatewayStatement("  show gateway whatever")).isTrue();
        assertThat(this.parser.mayBeGatewayStatement("SELECT 'CREATE GATEWAY SCHEMA x'")).isFalse();
        assertThat(this.parser.mayBeGatewayStatement("CREATE GATEWAYS")).isFalse();
    }

    @Test
    void leavesAnUnterminatedCommentAndALookalikeToTheDatabase() {
        assertThat(this.parser.mayBeGatewayStatement("/* CREATE GATEWAY SCHEMA accounts")).isFalse();
        assertThat(this.parser.mayBeGatewayStatement("-- CREATE GATEWAY SCHEMA accounts")).isFalse();
        assertThat(this.parser.mayBeGatewayStatement("CREATE GATEWAYS accounts")).isFalse();
        assertThat(this.parser.mayBeGatewayStatement("SELECT 1")).isFalse();
    }
}
