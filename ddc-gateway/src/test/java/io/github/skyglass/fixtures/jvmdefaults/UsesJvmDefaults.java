package io.github.skyglass.fixtures.jvmdefaults;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;

/** Breaks ADR-135 in every way the architecture test must find. */
public class UsesJvmDefaults {
    /** @return values that depend on the host */
    public Object[] hostDependent() {
        return new Object[] { ZoneId.systemDefault(), "A".toLowerCase(), "A".getBytes(), new Date(),
                LocalDateTime.now() };
    }
}
