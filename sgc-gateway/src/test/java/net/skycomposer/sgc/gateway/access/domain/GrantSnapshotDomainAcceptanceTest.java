package net.skycomposer.sgc.gateway.access.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import net.skycomposer.sgc.database.spi.SchemaGrants;
import net.skycomposer.sgc.database.spi.SessionRole;

/** The rules of {@link GrantSnapshot}, on the domain class alone (ADR-41). */
public class GrantSnapshotDomainAcceptanceTest {
    private static final Instant REFRESHED = Instant.parse("2026-12-17T12:00:00Z");
    private static final Pattern WRITE = Pattern.compile("(INSERT|UPDATE|DELETE|MERGE)(?: \\(([^)]*)\\))?"
            + "(?: READING \\(([^)]*)\\))?(?: FROM (\\S+))?(?: CALLING (\\S+))?");
    private static final Pattern HELD = Pattern.compile("(SELECT|INSERT|UPDATE|DELETE)(?:\\(([^)]*)\\))?");

    private String schema;
    private String table;
    private List<String> columns;
    private long age;
    private boolean rowSecurity;
    private final Map<String, String> sequences = new HashMap<>();
    private final Map<String, SchemaGrants.RoleGrants> roles = new HashMap<>();
    private Duration maxAge = Duration.ofSeconds(60);
    private Optional<GrantRefusal> refusal;
    private boolean covered;

    @Given("a grant snapshot of {string} with the columns {string}, refreshed {int} second(s) ago")
    public void aGrantSnapshot(final String qualified, final String names, final int seconds) {
        this.schema = qualified.substring(0, qualified.indexOf('.'));
        this.table = qualified.substring(qualified.indexOf('.') + 1);
        this.columns = list(names);
        this.age = seconds;
    }

    @Given("the role {string} holds {string} on {string}")
    public void theRoleHolds(final String role, final String held, final String qualified) {
        if ("NO USAGE".equals(held)) {
            this.roles.remove(role);
            return;
        }
        final Map<String, Set<String>> privileges = new HashMap<>();
        boolean delete = false;
        boolean bypass = false;
        for (final String privilege : held.split(",\\s*(?![^(]*\\))")) {
            if ("BYPASS ROW SECURITY".equals(privilege)) {
                bypass = true;
                continue;
            }
            final Matcher matcher = HELD.matcher(privilege);
            assertThat(matcher.matches()).as(privilege).isTrue();
            delete |= "DELETE".equals(matcher.group(1));
            privileges.computeIfAbsent(matcher.group(1), kind -> new HashSet<>())
                    .addAll(matcher.group(2) == null ? this.columns : list(matcher.group(2)));
        }
        this.roles.put(role, new SchemaGrants.RoleGrants(Map.of(this.table, new SchemaGrants.TablePrivileges(
                privileges.getOrDefault("SELECT", Set.of()), privileges.getOrDefault("INSERT", Set.of()),
                privileges.getOrDefault("UPDATE", Set.of()), delete, bypass)), Set.of()));
    }

    @Given("the column {string} of {string} takes its default from the sequence {string}")
    public void theColumnTakesItsDefault(final String column, final String qualified, final String sequence) {
        this.sequences.put(column, sequence);
    }

    @Given("{string} has row-level security")
    public void hasRowLevelSecurity(final String qualified) {
        this.rowSecurity = true;
    }

    @Given("the snapshot's maximum age is {int} seconds")
    public void theMaximumAgeIs(final int seconds) {
        this.maxAge = Duration.ofSeconds(seconds);
    }

    // [at -> scn~domain-grant-snapshot_allows-a-write-the-role-may-make~1]
    // [at -> scn~domain-grant-snapshot_refuses-a-missing-privilege~1]
    // [at -> scn~domain-grant-snapshot_needs-the-sequence-of-a-default~1]
    // [at -> scn~domain-grant-snapshot_refuses-row-level-security~1]
    // [at -> scn~domain-grant-snapshot_refuses-what-it-cannot-decide~1]
    @When("{string} writes {string}")
    public void writes(final String role, final String write) {
        decide(SessionRole.of(role), write, this.age);
    }

    // [at -> scn~domain-grant-snapshot_refuses-a-changed-role~1]
    @When("{string} writes {string} after changing its role")
    public void writesAfterChangingItsRole(final String role, final String write) {
        decide(new SessionRole(role, true), write, this.age);
    }

    // [at -> scn~domain-grant-snapshot_refuses-an-old-snapshot~1]
    @When("{string} writes {string} {int} seconds after the refresh")
    public void writesAfterTheRefresh(final String role, final String write, final int seconds) {
        decide(SessionRole.of(role), write, seconds);
    }

    // [at -> scn~domain-grant-snapshot_covers-only-the-tables-and-columns-it-knows~1]
    @When("a write names {string}")
    public void aWriteNames(final String write) {
        this.covered = snapshot().covers(granted(write));
    }

    @Then("the snapshot covers it")
    public void theSnapshotCoversIt() {
        assertThat(this.covered).isTrue();
    }

    @Then("the snapshot does not cover it")
    public void theSnapshotDoesNotCoverIt() {
        assertThat(this.covered).isFalse();
    }

    @Then("the write is allowed")
    public void theWriteIsAllowed() {
        assertThat(this.refusal).isEmpty();
    }

    @Then("the write is refused with SQLSTATE {string} and {string}")
    public void theWriteIsRefused(final String sqlState, final String code) {
        assertThat(this.refusal).hasValueSatisfying(refused -> {
            assertThat(refused.sqlState()).isEqualTo(sqlState);
            assertThat(refused.message()).startsWith(code + ":");
        });
    }

    @Then("the write is refused with SQLSTATE {string} and {string} naming {string}")
    public void theWriteIsRefusedNaming(final String sqlState, final String code, final String privilege) {
        theWriteIsRefused(sqlState, code);
        assertThat(this.refusal.orElseThrow().message()).contains(privilege);
    }

    private void decide(final SessionRole role, final String write, final long seconds) {
        this.refusal = snapshot().refusal(role, granted(write), REFRESHED.plusSeconds(seconds), this.maxAge);
    }

    private GrantedWrite granted(final String write) {
        final Matcher matcher = WRITE.matcher(write);
        assertThat(matcher.matches()).as(write).isTrue();
        return new GrantedWrite(GrantedWrite.Kind.valueOf(matcher.group(1)), this.schema, this.table,
                matcher.group(2) == null ? List.of() : list(matcher.group(2)),
                matcher.group(3) == null ? Set.of() : Set.copyOf(list(matcher.group(3))), matcher.group(4) != null,
                false, matcher.group(5) == null ? Set.of() : Set.of(matcher.group(5)));
    }

    private GrantSnapshot snapshot() {
        return new GrantSnapshot(new SchemaGrants(this.schema,
                List.of(new SchemaGrants.Table(this.table, this.columns, this.rowSecurity, this.sequences)),
                this.roles), REFRESHED);
    }

    private static List<String> list(final String names) {
        return new ArrayList<>(Arrays.stream(names.split(",")).map(String::strip).filter(name -> !name.isEmpty())
                .toList());
    }
}
