package io.github.skyglass.ddc.gateway;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

class JvmDefaultsStartupCheckTest {

    // [utest -> dsn~no-jvm-defaults~1]
    @Test
    void refusesAJvmWhoseDefaultCharsetIsNotUtf8() {
        assertThatThrownBy(() -> JvmDefaultsStartupCheck.check(StandardCharsets.ISO_8859_1))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("ISO-8859-1")
                .hasMessageContaining("-Dfile.encoding=UTF-8");
    }

    // [utest -> dsn~no-jvm-defaults~1]
    @Test
    void startsOnAUtf8Jvm() {
        assertThatCode(() -> new JvmDefaultsStartupCheck().afterPropertiesSet()).doesNotThrowAnyException();
    }
}
