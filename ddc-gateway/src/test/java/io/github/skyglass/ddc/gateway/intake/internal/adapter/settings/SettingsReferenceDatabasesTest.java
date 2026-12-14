package io.github.skyglass.ddc.gateway.intake.internal.adapter.settings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import io.github.skyglass.ddc.gateway.intake.domain.ReferenceDatabase;

class SettingsReferenceDatabasesTest {

    @Test
    void readsEveryReferenceFromItsUrl() {
        final SettingsReferenceDatabases references = new SettingsReferenceDatabases(new MockEnvironment()
                .withProperty("ddc.gateway.references.rewind-bank.url", "postgresql://db.bank:6432/bank")
                .withProperty("ddc.gateway.references.reference.url", "postgresql://db.bank/postgres")
                .withProperty("ddc.gateway.references.lake.url", "Iceberg://catalog.bank/lake"));

        assertThat(references.find("rewind-bank")).contains(new ReferenceDatabase("rewind-bank", "db.bank", 6432,
                "bank", "postgresql"));
        assertThat(references.find("reference")).contains(new ReferenceDatabase("reference", "db.bank", 5432,
                "postgres", "postgresql"));
        assertThat(references.find("archive")).isEmpty();
        assertThat(references.find("lake")).map(ReferenceDatabase::provider).contains("iceberg");
        assertThat(references.all()).extracting(ReferenceDatabase::name).containsExactly("lake", "reference",
                "rewind-bank");
    }

    @Test
    void refusesAUrlWithoutHostOrDatabase() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new SettingsReferenceDatabases(
                        Map.of("bank", new SettingsReferenceDatabases.Setting("postgresql://db.bank"))))
                .withMessageStartingWith("E-DDC-24: The address 'postgresql://db.bank' of reference 'bank' is invalid")
                .withMessageContaining("ddc.gateway.references.bank.url");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new SettingsReferenceDatabases(Map.of("bank", new SettingsReferenceDatabases.Setting(null))))
                .withMessageStartingWith("E-DDC-24:");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new SettingsReferenceDatabases(
                        Map.of("bank", new SettingsReferenceDatabases.Setting("db.bank:5432/bank"))))
                .withMessageContaining("no provider");
    }
}
