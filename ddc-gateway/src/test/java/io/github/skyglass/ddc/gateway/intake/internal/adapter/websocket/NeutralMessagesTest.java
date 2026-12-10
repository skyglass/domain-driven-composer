package io.github.skyglass.ddc.gateway.intake.internal.adapter.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.database.spi.MetadataQuery;
import io.github.skyglass.ddc.database.spi.ResultColumn;
import io.github.skyglass.ddc.gateway.Secret;
import io.github.skyglass.ddc.gateway.intake.application.service.NeutralLogin;
import io.github.skyglass.ddc.gateway.intake.application.service.NeutralResult;

/** The JSON messages of the WebSocket protocol, and the protocol document that describes them. */
class NeutralMessagesTest {
    private static final Path DOCUMENT = Path.of("../doc/api/websocket-protocol-v1.md");

    @Test
    // [utest -> dsn~database-neutral-protocol-over-websocket~1]
    void theProtocolDocumentListsExactlyTheCommandsTheCodeAccepts() throws IOException {
        final Matcher headings = Pattern.compile("(?m)^### `(\\w+)`$").matcher(Files.readString(DOCUMENT));
        final List<String> documented = headings.results().map(heading -> heading.group(1)).toList();
        assertThat(documented).containsExactlyElementsOf(Arrays.stream(NeutralMessages.Command.values())
                .map(NeutralMessages.Command::messageName).toList());
    }

    @Test
    void readsEachKindOfLogin() throws Exception {
        assertThat(login("{\"command\":\"login\",\"protocolVersion\":1,\"user\":\"teller\",\"password\":\"p\"}")
                .credentials()).isInstanceOfSatisfying(NeutralLogin.DatabasePassword.class, password -> {
                    assertThat(password.role()).isEqualTo("teller");
                    assertThat(text(password.password())).isEqualTo("p");
                });
        assertThat(login("{\"command\":\"login\",\"protocolVersion\":1,\"user\":\"bank_app\",\"accessToken\":\"t\"}")
                .credentials()).isInstanceOfSatisfying(NeutralLogin.AccessToken.class, token -> {
                    assertThat(token.role()).isEqualTo("bank_app");
                    assertThat(text(token.token())).isEqualTo("t");
                });
        final NeutralLogin secret = login("{\"command\":\"login\",\"protocolVersion\":2,\"database\":\"rewind-bank\","
                + "\"clientId\":\"bank-app\",\"clientSecret\":\"s\",\"clientName\":\"bank\",\"driverName\":\"ddc-jdbc\"}");
        assertThat(secret.credentials()).isInstanceOfSatisfying(NeutralLogin.ClientSecret.class, client -> {
            assertThat(client.role()).isEqualTo("bank-app");
            assertThat(text(client.secret())).isEqualTo("s");
            assertThat(client.kind()).isEqualTo("client-secret");
        });
        assertThat(secret.protocolVersion()).isEqualTo(2);
        assertThat(secret.database()).isEqualTo("rewind-bank");
        assertThat(secret.client()).isEqualTo(new NeutralLogin.ClientDetails("bank", null, "ddc-jdbc"));
        assertThat(secret.client().version()).isEqualTo("unknown");
    }

    @Test
    void keepsSecretsOutOfTheLoginsText() {
        assertThat(new NeutralLogin.DatabasePassword("teller", Secret.of("hunter2")))
                .hasToString("DatabasePassword[role=teller]");
        assertThat(new NeutralLogin.AccessToken("bank_app", Secret.of("eyJ"))).hasToString("AccessToken[role=bank_app]");
        assertThat(new NeutralLogin.ClientSecret("bank-app", Secret.of("s3"))).hasToString("ClientSecret[role=bank-app]");
        assertThat(new NeutralLogin.DatabasePassword("teller", Secret.of("p")).kind()).isEqualTo("password");
        assertThat(new NeutralLogin.AccessToken("bank_app", Secret.of("t")).kind()).isEqualTo("token");
        assertThat(new NeutralLogin.ClientDetails(" ", null, "ddc-jdbc")).isEqualTo(new NeutralLogin.ClientDetails(
                "unknown", "unknown", "ddc-jdbc"));
    }

    @Test
    void refusesMessagesItCannotRead() {
        assertThatThrownBy(() -> NeutralMessages.request("not json")).isInstanceOf(
                NeutralMessages.MalformedMessage.class).hasMessageStartingWith("is no JSON");
        assertThatThrownBy(() -> NeutralMessages.request("[1]")).hasMessage("is no JSON object with a command");
        assertThatThrownBy(() -> NeutralMessages.command(NeutralMessages.request("{\"command\":\"drop\"}")))
                .hasMessage("names the unknown command drop");
        assertThatThrownBy(() -> login("{\"command\":\"login\",\"user\":\"teller\"}"))
                .hasMessage("carries no protocolVersion");
        assertThatThrownBy(() -> login("{\"command\":\"login\",\"protocolVersion\":1,\"user\":\"teller\"}"))
                .hasMessageStartingWith("carries no user with a password");
        assertThatThrownBy(() -> login("{\"command\":\"login\",\"protocolVersion\":1,\"user\":\"teller\","
                + "\"password\":\" \"}")).hasMessage("carries a blank password");
        assertThatThrownBy(() -> NeutralMessages.required(NeutralMessages.request("{\"command\":\"execute\"}"),
                "sqlText")).hasMessage("carries no text sqlText");
        assertThatThrownBy(() -> NeutralMessages.fetchSize(NeutralMessages.request(
                "{\"command\":\"execute\",\"fetchSize\":0}"))).hasMessage("carries a fetchSize below 1");
        assertThatThrownBy(() -> NeutralMessages.sqlTexts(NeutralMessages.request(
                "{\"command\":\"executeBatch\",\"sqlTexts\":[1]}"))).hasMessageContaining("is no text");
        assertThatThrownBy(() -> NeutralMessages.parameters(NeutralMessages.request(
                "{\"command\":\"executePreparedStatement\",\"parameters\":[1]}"))).hasMessageContaining("list of lists");
        assertThat(NeutralMessages.malformed(new NeutralMessages.MalformedMessage("carries no text sqlText")))
                .contains("\"sqlState\":\"08P01\"").contains("E-GW-54: The message carries no text sqlText.");
    }

    @Test
    void readsParametersAttributesAndMetadataRequests() throws Exception {
        assertThat(NeutralMessages.parameters(NeutralMessages.request("{\"command\":\"x\",\"parameters\":"
                + "[[1, 2.5, \"a\", true, null, 99999999999999999999]]}"))).containsExactly(Arrays.asList(1L,
                        new BigDecimal("2.5"), "a", true, null, new java.math.BigInteger("99999999999999999999")));
        assertThat(NeutralMessages.parameters(NeutralMessages.request("{\"command\":\"x\"}"))).containsExactly(
                List.of());
        assertThat(NeutralMessages.fetchSize(NeutralMessages.request("{\"command\":\"x\"}"))).isEqualTo(1000);
        final var attributes = NeutralMessages.request(
                "{\"command\":\"setAttributes\",\"attributes\":{\"autocommit\":false,\"currentSchema\":\"accounts\"}}");
        assertThat(NeutralMessages.autocommit(attributes)).contains(false);
        assertThat(NeutralMessages.currentSchema(attributes)).contains("accounts");
        assertThat(NeutralMessages.autocommit(NeutralMessages.request("{\"command\":\"x\"}"))).isEmpty();
        assertThat(metadata("{\"metadataType\":\"schemas\",\"schemaPattern\":\"acc%\"}"))
                .isEqualTo(new MetadataQuery.Schemas(null, "acc%"));
        assertThat(metadata("{\"metadataType\":\"tables\",\"schemaPattern\":\"accounts\",\"types\":[\"TABLE\"]}"))
                .isEqualTo(new MetadataQuery.Tables(null, "accounts", null, List.of("TABLE")));
        assertThat(metadata("{\"metadataType\":\"columns\",\"tablePattern\":\"account\"}"))
                .isEqualTo(new MetadataQuery.Columns(null, null, "account", null));
        assertThat(metadata("{\"metadataType\":\"primaryKeys\",\"schema\":\"accounts\",\"table\":\"account\"}"))
                .isEqualTo(new MetadataQuery.PrimaryKeys(null, "accounts", "account"));
        assertThat(metadata("{\"metadataType\":\"types\"}")).isEqualTo(new MetadataQuery.Types());
        assertThatThrownBy(() -> metadata("{\"metadataType\":\"indexes\"}")).hasMessageContaining("indexes");
    }

    @Test
    void writesResultsAndValuesAsJson() {
        final NeutralResult.ResultSet rows = new NeutralResult.ResultSet(3, List.of(new ResultColumn("balance",
                "NUMERIC", "numeric", 10, 2, true)), List.of(Arrays.asList(new BigDecimal("250.00")),
                        Arrays.asList((Object) null)), true);
        assertThat(NeutralMessages.ok(NeutralMessages.result(rows))).isEqualTo("{\"status\":\"ok\",\"responseData\":"
                + "{\"resultType\":\"resultSet\",\"resultSet\":{\"resultSetHandle\":3,\"hasMore\":true,\"columns\":"
                + "[{\"name\":\"balance\",\"type\":\"NUMERIC\",\"typeName\":\"numeric\",\"precision\":10,\"scale\":2,"
                + "\"nullable\":true}],\"rows\":[[250.00],[null]]}}}");
        assertThat(NeutralMessages.ok(NeutralMessages.result(new NeutralResult.RowCount(2))))
                .contains("\"resultType\":\"rowCount\",\"rowCount\":2");
        assertThat(NeutralMessages.ok(NeutralMessages.result(new NeutralResult.RowCounts(List.of(1L, 0L)))))
                .contains("\"rowCounts\":[1,0]");
        assertThat(NeutralMessages.ok(null)).isEqualTo("{\"status\":\"ok\"}");
        assertThat(NeutralMessages.ok(NeutralMessages.chunk(rows))).contains("\"resultSet\":{\"resultSetHandle\":3");
        assertThat(NeutralMessages.ok(NeutralMessages.prepared(4))).contains("\"statementHandle\":4");
        assertThat(NeutralMessages.ok(NeutralMessages.attributes(Map.of("autocommit", true))))
                .contains("\"attributes\":{\"autocommit\":true}");
        assertThat(NeutralMessages.ok(NeutralMessages.loggedIn(1, "postgresql", "s")))
                .contains("\"protocolVersion\":1,\"provider\":\"postgresql\",\"sessionId\":\"s\"");
        assertThat(NeutralMessages.sessionEnded("57P01", "E-GW-42: drained")).contains("\"event\":\"sessionEnded\"")
                .contains("\"sqlState\":\"57P01\"");
        final UUID id = UUID.fromString("3f1c5e2a-0000-4000-8000-000000000001");
        assertThat(Arrays.stream(new Object[] { 1, 2L, (short) 3, 1.5d, 2.5f, "a", new byte[] { 1, 2 },
                java.time.LocalDate.of(2026, 12, 10), java.time.LocalTime.of(12, 0),
                LocalDateTime.of(2026, 12, 10, 12, 0), id, false })
                .map(value -> NeutralMessages.json(value).toString()).toList()).containsExactly("1", "2", "3", "1.5",
                        "2.5", "\"a\"", "\"AQI=\"", "\"2026-12-10\"", "\"12:00\"", "\"2026-12-10T12:00\"",
                        "\"" + id + "\"", "false");
    }

    @Test
    void keepsACloseReasonWithinItsLimitAndItsErrorCode() {
        assertThat(WebSocketSession.reason("E-GW-53: short")).isEqualTo("E-GW-53: short");
        assertThat(WebSocketSession.reason("E-GW-53: " + "x".repeat(200))).isEqualTo("E-GW-53");
    }

    private static String text(final Secret secret) {
        return secret.use(String::new);
    }

    private static NeutralLogin login(final String text) throws NeutralMessages.MalformedMessage {
        return NeutralMessages.login(NeutralMessages.request(text));
    }

    private static MetadataQuery metadata(final String fields) throws NeutralMessages.MalformedMessage {
        return NeutralMessages.metadata(NeutralMessages.request("{\"command\":\"getMetadata\","
                + fields.substring(1)));
    }
}
