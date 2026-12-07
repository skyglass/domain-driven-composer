package io.github.skyglass.fixtures.naming;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

/** A test class whose name ends in neither Test nor IT, so no build would run it. */
@Disabled("a fixture of NamingArchitectureTest, never run")
class AccountChecks {
    @Test
    void neverRuns() {
        // the fixture only has to declare a test
    }
}
