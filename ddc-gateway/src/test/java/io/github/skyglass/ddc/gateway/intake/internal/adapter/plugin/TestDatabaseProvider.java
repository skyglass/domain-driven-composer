package io.github.skyglass.ddc.gateway.intake.internal.adapter.plugin;

import java.util.EnumSet;
import java.util.Set;

import io.github.skyglass.ddc.database.spi.DatabaseProvider;
import io.github.skyglass.ddc.database.spi.LoginCredentials;
import io.github.skyglass.ddc.database.spi.ProviderCapability;
import io.github.skyglass.ddc.database.spi.ProviderEndpoint;
import io.github.skyglass.ddc.database.spi.ProviderException;
import io.github.skyglass.ddc.database.spi.ProviderSession;

/** A provider that only the jars of {@link InstalledProviders} install, named by its subclass. */
public class TestDatabaseProvider implements DatabaseProvider {
    private final String name;

    /** The provider named {@code test}. */
    public TestDatabaseProvider() {
        this("test");
    }

    TestDatabaseProvider(final String name) {
        this.name = name;
    }

    @Override
    public String name() {
        return this.name;
    }

    @Override
    public Set<ProviderCapability> capabilities() {
        return EnumSet.of(ProviderCapability.PASSWORD_LOGIN);
    }

    @Override
    public ProviderSession open(final ProviderEndpoint endpoint, final LoginCredentials login)
            throws ProviderException {
        throw new ProviderException("08001", "The test provider opens no session.", null);
    }

    /** A second provider that claims the name {@code postgresql}. */
    public static final class SecondPostgresql extends TestDatabaseProvider {
        /** Claims {@code postgresql}. */
        public SecondPostgresql() {
            super("postgresql");
        }
    }

    /** A provider that fails while it is created. */
    public static final class Failing extends TestDatabaseProvider {
        /** @throws IllegalStateException always */
        public Failing() {
            super(fail());
        }

        private static String fail() {
            throw new IllegalStateException("the provider's configuration is missing");
        }
    }
}
