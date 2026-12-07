package io.github.skyglass.ddc.gateway;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.stereotype.Component;

/**
 * Refuses to start on a JVM whose default charset is not UTF-8 (ADR-135): no value the gateway stores may depend on the
 * machine it runs on. The time zone and the locale cannot leak, because no production code uses their defaults
 * ({@code JvmDefaultsArchitectureTest}). This is the one class that reads the default, to check it.
 */
@Component
public class JvmDefaultsStartupCheck implements InitializingBean {

    /**
     * @param defaultCharset the JVM's default charset
     * @throws IllegalStateException if it is not UTF-8
     */
    // [impl -> dsn~no-jvm-defaults~1]
    static void check(final Charset defaultCharset) {
        if (!StandardCharsets.UTF_8.equals(defaultCharset)) {
            throw new IllegalStateException("The JVM's default charset is " + defaultCharset
                    + ", but the gateway needs UTF-8. Start the JVM with -Dfile.encoding=UTF-8.");
        }
    }

    @Override
    public void afterPropertiesSet() {
        check(Charset.defaultCharset());
    }
}
