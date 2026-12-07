package io.github.skyglass.ddc.gateway.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaField;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;

import io.github.skyglass.fixtures.sensitive.LoginRequest;

/**
 * A credential or a token never reaches a log or an exception message (ADR-136): a field that holds one has a type whose
 * {@code toString()} redacts it, never a plain {@code String}, {@code char[]}, or {@code byte[]}, which every logger,
 * exception message, and generated record {@code toString()} would print. {@code Canary} proves at run time that a
 * planted value appears in no captured output.
 */
class SensitiveDataArchitectureTest {
    private static final Pattern SENSITIVE_NAME = Pattern.compile("(?i).*(password|secret|token|credential).*");

    static final ArchRule SENSITIVE_FIELDS_ARE_REDACTED = noFields()
            .that(DescribedPredicate.describe("hold a credential or a token",
                    (JavaField field) -> SENSITIVE_NAME.matcher(field.getName()).matches() && !field.getModifiers()
                            .contains(com.tngtech.archunit.core.domain.JavaModifier.STATIC)))
            .should().haveRawType(String.class).orShould().haveRawType(CharSequence.class).orShould()
            .haveRawType(char[].class).orShould().haveRawType(byte[].class).allowEmptyShould(true)
            .because("ADR-136: a credential or token is held by a type whose toString() redacts it");

    // [utest -> dsn~no-sensitive-data-in-logs~1]
    @Test
    void productionCodeHoldsNoCredentialInPlainText() {
        SENSITIVE_FIELDS_ARE_REDACTED.check(ProductionClasses.ALL);
    }

    // [utest -> dsn~no-sensitive-data-in-logs~1]
    @Test
    void detectsACredentialAndATokenInPlainText() {
        assertThatThrownBy(() -> SENSITIVE_FIELDS_ARE_REDACTED.check(new ClassFileImporter()
                .importClasses(LoginRequest.class))).hasMessageContaining("password")
                .hasMessageContaining("accessToken").hasMessageNotContaining("user>");
    }
}
