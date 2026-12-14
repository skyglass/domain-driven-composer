package io.github.skyglass.ddc.jdbc;

import static io.github.skyglass.ddc.jdbc.DdcConnectionTest.login;
import static io.github.skyglass.ddc.jdbc.DdcConnectionTest.settings;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.node.ObjectNode;

/** The driver's session connects again only between statements, and never sends a statement twice (ADR-195). */
// [utest -> dsn~jdbc-driver-reconnects-only-between-statements~1]
class GatewaySessionTest {
    private static final String TWO_HOSTS = "jdbc:ddc://gw-1,gw-2/bank";
    private final List<String> opened = new ArrayList<>();

    @Test
    void connectsToTheNextHostBetweenStatements() throws SQLException {
        final ScriptedTransport first = new ScriptedTransport().loggedIn().ok(null);
        final ScriptedTransport second = new ScriptedTransport().loggedIn().ok("{\"rowCount\":1}");
        final GatewaySession session = GatewaySession.logIn(settings(TWO_HOSTS, login("bank-app", "s")),
                hosts(Map.of("gw-1", List.of(first), "gw-2", List.of(second))));
        session.answer(execute());
        first.close();
        assertThat(session.answer(execute()).path("rowCount").asInt()).isEqualTo(1);
        assertThat(this.opened).containsExactly("gw-1", "gw-2");
        assertThat(session.generation()).isEqualTo(1);
        assertThat(commands(second)).containsExactly("login", "execute");
    }

    @Test
    void triesTheNextHostWhenTheFirstCannotBeReached() throws SQLException {
        final ScriptedTransport second = new ScriptedTransport().loggedIn();
        GatewaySession.logIn(settings(TWO_HOSTS, login("bank-app", "s")), hosts(Map.of("gw-2", List.of(second))));
        assertThat(this.opened).containsExactly("gw-1", "gw-2");
    }

    @Test
    void reportsTheFirstHostThatCannotBeReachedWithTheOthers() {
        assertThatThrownBy(() -> GatewaySession.logIn(settings(TWO_HOSTS, login("bank-app", "s")), hosts(Map.of())))
                .hasMessage("unreachable gw-1").satisfies(failure -> assertThat(failure.getSuppressed())
                        .extracting(Throwable::getMessage).containsExactly("unreachable gw-2"));
    }

    @Test
    void triesTheNextHostWhenAnInstanceIsFull() throws SQLException {
        final ScriptedTransport full = new ScriptedTransport().error("53300", "E-DDC-41: the instance is full");
        final ScriptedTransport second = new ScriptedTransport().loggedIn();
        GatewaySession.logIn(settings(TWO_HOSTS, login("bank-app", "s")),
                hosts(Map.of("gw-1", List.of(full), "gw-2", List.of(second))));
        assertThat(this.opened).containsExactly("gw-1", "gw-2");
        assertThat(full.isOpen()).isFalse();
    }

    @Test
    void reportsAFullInstanceWhenNoOtherHostTakesTheLogin() {
        final ScriptedTransport full = new ScriptedTransport().error("53300", "E-DDC-41: the instance is full");
        assertThatThrownBy(() -> GatewaySession.logIn(settings("jdbc:ddc://gw/bank", login("bank-app", "s")),
                hosts(Map.of("gw", List.of(full))))).extracting("SQLState").isEqualTo("53300");
    }

    @Test
    void triesNoOtherHostWhenTheLoginIsRefused() {
        final ScriptedTransport first = new ScriptedTransport().error("28P01", "password authentication failed");
        assertThatThrownBy(() -> GatewaySession.logIn(settings(TWO_HOSTS, login("bank-app", "s")),
                hosts(Map.of("gw-1", List.of(first))))).extracting("SQLState").isEqualTo("28P01");
        assertThat(this.opened).containsExactly("gw-1");
        assertThat(first.isOpen()).isFalse();
    }

    @Test
    void reportsALostTransactionOnceAndThenConnectsAgainWithTheSessionsAttributes() throws SQLException {
        final ScriptedTransport first = new ScriptedTransport().loggedIn().ok(null).ok(null);
        final ScriptedTransport again = new ScriptedTransport().loggedIn().ok(null).ok(null);
        final GatewaySession session = GatewaySession.logIn(settings("jdbc:ddc://gw/bank", login("bank-app", "s")),
                hosts(Map.of("gw", List.of(first, again))));
        session.setAttributes(Json.MAPPER.createObjectNode().put("autocommit", false));
        session.answer(execute());
        first.close();
        assertThatThrownBy(() -> session.answer(execute())).hasMessageStartingWith("E-JDBC-30")
                .extracting("SQLState").isEqualTo("08006");
        session.answer(execute());
        assertThat(commands(again)).containsExactly("login", "setAttributes", "execute");
        assertThat(again.sent().get(1).path("attributes").path("autocommit").asBoolean(true)).isFalse();
    }

    @Test
    void rollsBackALostTransactionWithoutAConnection() throws SQLException {
        final ScriptedTransport first = new ScriptedTransport().loggedIn().ok(null).ok(null);
        final GatewaySession session = GatewaySession.logIn(settings("jdbc:ddc://gw/bank", login("bank-app", "s")),
                hosts(Map.of("gw", List.of(first))));
        session.setAttributes(Json.MAPPER.createObjectNode().put("autocommit", false));
        session.answer(execute());
        first.close();
        assertThat(session.answer(Json.command("rollback")).isEmpty()).isTrue();
        assertThat(this.opened).containsExactly("gw");
    }

    @Test
    void neverSendsAStatementAgainThatWasLostAfterItWasSent() throws SQLException {
        final ScriptedTransport first = new ScriptedTransport().loggedIn().lost();
        final ScriptedTransport again = new ScriptedTransport().loggedIn().ok(null);
        final GatewaySession session = GatewaySession.logIn(settings("jdbc:ddc://gw/bank", login("bank-app", "s")),
                hosts(Map.of("gw", List.of(first, again))));
        assertThatThrownBy(() -> session.answer(execute())).hasMessageStartingWith("E-JDBC-29")
                .hasMessageContaining("Check whether the statement took effect").extracting("SQLState")
                .isEqualTo("08006");
        assertThat(this.opened).containsExactly("gw");
        session.answer(Json.command("getAttributes"));
        assertThat(commands(again)).containsExactly("login", "getAttributes");
    }

    @Test
    void reportsAStatementLostInATransactionAsALostTransaction() throws SQLException {
        final ScriptedTransport first = new ScriptedTransport().loggedIn().ok(null).ok(null).lost();
        final GatewaySession session = GatewaySession.logIn(settings("jdbc:ddc://gw/bank", login("bank-app", "s")),
                hosts(Map.of("gw", List.of(first))));
        session.setAttributes(Json.MAPPER.createObjectNode().put("autocommit", false));
        session.answer(execute());
        assertThatThrownBy(() -> session.answer(execute())).hasMessageStartingWith("E-JDBC-30");
    }

    @Test
    void stopsWaitingForAnAnswerWhenTheThreadIsInterruptedAndKeepsTheInterrupt() throws SQLException {
        final ScriptedTransport first = new ScriptedTransport().loggedIn().silent();
        final GatewaySession session = GatewaySession.logIn(settings("jdbc:ddc://gw/bank", login("bank-app", "s")),
                hosts(Map.of("gw", List.of(first))));
        Thread.currentThread().interrupt();
        assertThatThrownBy(() -> session.answer(execute())).isInstanceOf(SQLException.class);
        assertThat(Thread.interrupted()).isTrue();
    }

    @Test
    void stopsWaitingForTheLoginWhenTheThreadIsInterruptedAndKeepsTheInterrupt() throws SQLException {
        final ScriptedTransport first = new ScriptedTransport().silent();
        final ConnectionSettings settings = settings("jdbc:ddc://gw/bank", login("bank-app", "s"));
        Thread.currentThread().interrupt();
        assertThatThrownBy(() -> GatewaySession.logIn(settings, hosts(Map.of("gw", List.of(first)))))
                .isInstanceOf(SQLException.class);
        assertThat(Thread.interrupted()).isTrue();
    }

    @Test
    void reportsACommitLostOnTheWayAsOneWhoseEffectIsUnknown() throws SQLException {
        final ScriptedTransport first = new ScriptedTransport().loggedIn().ok(null).ok(null).lost();
        final GatewaySession session = GatewaySession.logIn(settings("jdbc:ddc://gw/bank", login("bank-app", "s")),
                hosts(Map.of("gw", List.of(first))));
        session.setAttributes(Json.MAPPER.createObjectNode().put("autocommit", false));
        session.answer(execute());
        assertThatThrownBy(() -> session.answer(Json.command("commit"))).hasMessageStartingWith("E-JDBC-33")
                .hasMessageContaining("whether the transaction was committed is unknown")
                .isInstanceOfSatisfying(SQLException.class, unknown -> assertThat(unknown.getSQLState())
                        .isEqualTo("08007"));
    }

    @Test
    void reportsAnotherCommandLostOnTheWayAsALostConnection() throws SQLException {
        final ScriptedTransport first = new ScriptedTransport().loggedIn().lost();
        final GatewaySession session = GatewaySession.logIn(settings("jdbc:ddc://gw/bank", login("bank-app", "s")),
                hosts(Map.of("gw", List.of(first))));
        assertThatThrownBy(() -> session.answer(Json.command("getAttributes"))).hasMessageStartingWith("E-JDBC-5");
    }

    @Test
    void sendsACommandThatNeverLeftOnANewConnection() throws SQLException {
        final ScriptedTransport first = new ScriptedTransport().loggedIn().notSent();
        final ScriptedTransport again = new ScriptedTransport().loggedIn().ok("{\"rowCount\":1}");
        final GatewaySession session = GatewaySession.logIn(settings("jdbc:ddc://gw/bank", login("bank-app", "s")),
                hosts(Map.of("gw", List.of(first, again))));
        assertThat(session.answer(execute()).path("rowCount").asInt()).isEqualTo(1);
        assertThat(commands(again)).containsExactly("login", "execute");
    }

    @Test
    void refusesAResultOrStatementOfAConnectionThatWasReplaced() throws SQLException {
        final ScriptedTransport first = new ScriptedTransport().loggedIn();
        final ScriptedTransport again = new ScriptedTransport().loggedIn();
        final GatewaySession session = GatewaySession.logIn(settings("jdbc:ddc://gw/bank", login("bank-app", "s")),
                hosts(Map.of("gw", List.of(first, again))));
        final int before = session.generation();
        first.close();
        assertThatThrownBy(() -> session.answer(Json.command("fetch"), before, null, null))
                .hasMessageStartingWith("E-JDBC-32").extracting("SQLState").isEqualTo("08006");
    }

    @Test
    void logsInAgainWithAFreshTokenFromTheSupplier() throws SQLException {
        final AtomicInteger issued = new AtomicInteger();
        final Properties properties = new Properties();
        properties.setProperty("user", "bank_app");
        properties.put("ddc.tokenSupplier", (Supplier<String>) () -> "token-" + issued.incrementAndGet());
        final ScriptedTransport first = new ScriptedTransport().loggedIn();
        final ScriptedTransport again = new ScriptedTransport().loggedIn().ok(null);
        final GatewaySession session = GatewaySession.logIn(settings("jdbc:ddc://gw/bank?login=token", properties),
                hosts(Map.of("gw", List.of(first, again))));
        first.close();
        session.answer(execute());
        assertThat(first.sent().get(0).path("accessToken").asString()).isEqualTo("token-1");
        assertThat(again.sent().get(0).path("accessToken").asString()).isEqualTo("token-2");
    }

    @Test
    void explainsThatAFixedTokenCannotBeRenewed() throws SQLException {
        final Properties properties = new Properties();
        properties.setProperty("user", "bank_app");
        properties.setProperty("accessToken", "fixed");
        final ScriptedTransport first = new ScriptedTransport().loggedIn();
        final ScriptedTransport again = new ScriptedTransport().error("28000", "E-DDC-35: the token expired");
        final GatewaySession session = GatewaySession.logIn(settings("jdbc:ddc://gw/bank?login=token", properties),
                hosts(Map.of("gw", List.of(first, again))));
        first.close();
        assertThatThrownBy(() -> session.answer(execute())).hasMessageStartingWith("E-JDBC-31")
                .hasMessageContaining("ddc.tokenSupplier").hasMessageContaining("login=client-secret")
                .extracting("SQLState").isEqualTo("28000");
    }

    @Test
    void passesOnAnotherRefusalOfALoginAgain() throws SQLException {
        final ScriptedTransport first = new ScriptedTransport().loggedIn();
        final ScriptedTransport again = new ScriptedTransport().error("28P01", "password authentication failed");
        final GatewaySession session = GatewaySession.logIn(settings("jdbc:ddc://gw/bank", login("bank-app", "s")),
                hosts(Map.of("gw", List.of(first, again))));
        first.close();
        assertThatThrownBy(() -> session.answer(execute())).hasMessage("password authentication failed");
    }

    @Test
    void endsTheSessionWithoutADisconnectWhenTheConnectionIsLost() throws SQLException {
        final ScriptedTransport first = new ScriptedTransport().loggedIn();
        final GatewaySession session = GatewaySession.logIn(settings("jdbc:ddc://gw/bank", login("bank-app", "s")),
                hosts(Map.of("gw", List.of(first))));
        first.close();
        session.close();
        assertThat(commands(first)).containsExactly("login");
    }

    @Test
    void passesOnTheGatewaysRefusalOfALoginWithItsSqlState() {
        final ScriptedTransport first = new ScriptedTransport().ended("28000", "E-DDC-35: the token expired");
        assertThatThrownBy(() -> GatewaySession.logIn(settings("jdbc:ddc://gw/bank", login("bank-app", "s")),
                hosts(Map.of("gw", List.of(first))))).hasMessage("E-DDC-35: the token expired")
                .extracting("SQLState").isEqualTo("28000");
    }

    private static ObjectNode execute() {
        return Json.command("execute").put("sqlText", "UPDATE account_state SET balance = 0");
    }

    private static List<String> commands(final ScriptedTransport transport) {
        return transport.sent().stream().map(command -> command.path("command").asString()).toList();
    }

    /** Opens the scripted connections of each host in turn; a host without one left cannot be reached. */
    private GatewaySession.Opener hosts(final Map<String, List<ScriptedTransport>> scripts) {
        final Map<String, AtomicInteger> next = new java.util.HashMap<>();
        return address -> {
            this.opened.add(address.host());
            final List<ScriptedTransport> transports = scripts.getOrDefault(address.host(), List.of());
            final int index = next.computeIfAbsent(address.host(), host -> new AtomicInteger()).getAndIncrement();
            if (index >= transports.size()) {
                throw new SQLException("unreachable " + address.host(), "08001");
            }
            return transports.get(index);
        };
    }

    @Test
    void reportsEveryFullInstanceWhenNoneTakesTheLogin() {
        final ScriptedTransport first = new ScriptedTransport().error("53300", "E-DDC-41: gw-1 is full");
        final ScriptedTransport second = new ScriptedTransport().error("53300", "E-DDC-41: gw-2 is full");
        assertThatThrownBy(() -> GatewaySession.logIn(settings(TWO_HOSTS, login("bank-app", "s")),
                hosts(Map.of("gw-1", List.of(first), "gw-2", List.of(second))))).hasMessage("E-DDC-41: gw-1 is full")
                .satisfies(failure -> assertThat(failure.getSuppressed()).extracting(Throwable::getMessage)
                        .containsExactly("E-DDC-41: gw-2 is full"));
    }

    @Test
    void passesOnARefusalOfAFreshTokenFromTheSupplier() throws SQLException {
        final Properties properties = new Properties();
        properties.setProperty("user", "bank_app");
        properties.put("ddc.tokenSupplier", (Supplier<String>) () -> "fresh");
        final ScriptedTransport first = new ScriptedTransport().loggedIn();
        final ScriptedTransport again = new ScriptedTransport().error("28000", "E-DDC-34: refused");
        final GatewaySession session = GatewaySession.logIn(settings("jdbc:ddc://gw/bank?login=token", properties),
                hosts(Map.of("gw", List.of(first, again))));
        first.close();
        assertThatThrownBy(() -> session.answer(execute())).hasMessage("E-DDC-34: refused");
    }
}
