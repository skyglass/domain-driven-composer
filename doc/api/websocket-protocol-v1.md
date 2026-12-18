# The Gateway's WebSocket Protocol, Version 1

The gateway's own protocol works the same for every database provider, so one thin driver per language serves
PostgreSQL today and other databases later (ADR-152). A client connects to `wss://<gateway>:8765/ws/v1`, through a
Traefik TCP entry point of its own with TLS passed through, and trusts the gateway's own certificate (ADR-161).

## Connection

* **TLS:** the gateway's own certificate; the port is `sgc.gateway.ws.port` (8765 by default).
* **Browser pages:** a handshake that carries an `Origin` header is refused with HTTP 403 and `E-SGC-50`, unless the
  origin is listed in `sgc.gateway.ws.allowed-origins`; database drivers send no `Origin` header (ADR-185).
* **Messages:** one JSON object per text message, at most `sgc.gateway.ws.max-message-size` bytes (1 MiB by default);
  a larger one ends the session with the close status 1009 and `E-SGC-53`.
* **Order:** the first message must be `login`; anything else ends the session with the close status 1008 and
  `E-SGC-52`. The gateway answers each message in the order it came; `cancel` reaches the database at once, and its
  answer follows the answer of the statement it cancelled. While 1024 messages or `sgc.gateway.ws.max-waiting-size`
  bytes (4 MiB by default) wait for their answers, the gateway reads no more of the session's messages, so that TCP slows
  a fast client down; it reads on once answers went out. A `cancel` sent then waits behind the messages before it.
* **Idle sessions** close after `sgc.gateway.ws.idle-timeout` (1 hour by default).
* **Limit and drain:** the sessions share the instance's limit with the database's own protocol
  (`sgc.gateway.protocol.max-sessions`); one more is refused with SQLSTATE `53300` and `E-SGC-41`. When the instance
  drains, an idle session ends at once and a session in a transaction when the transaction ends, with `E-SGC-42`.

## Answers

A command that succeeds answers `{"status": "ok", "responseData": {...}}`; `responseData` is left out when there is
nothing to answer. A command that fails answers `{"status": "error", "exception": {"sqlState": "...", "text": "..."}}`
with the database's own SQLSTATE and message, or the gateway's, which starts with its error code and ends with a
mitigation. A succeeding answer carries `"warnings": ["..."]` when the gateway has warnings for the client since its
last answer, each given once, such as `W-SGC-96` with the transaction ID of an asynchronous write, or the dead letter
of one; `sgc-jdbc` returns them from `getWarnings()` of the statement, or of the connection after a commit. The
session's statements, commits, and rollbacks are decided as on PostgreSQL's wire protocol: the `/* sgc: async */`
marker, `SET sgc.write_mode`, and the write log apply alike. When the gateway ends a session, it sends
`{"status": "error", "event": "sessionEnded", "exception": {...}}` and closes the connection, with the error code as
the close reason.

A result set is:

```json
{"resultSetHandle": 1, "hasMore": true,
 "columns": [{"name": "balance", "type": "NUMERIC", "typeName": "numeric", "precision": 10, "scale": 2,
              "nullable": true}],
 "rows": [[250.00], [75.00]]}
```

`type` is the JDBC type's name, such as `NUMERIC` or `VARCHAR`; numbers, text, and booleans are JSON values, times
are ISO 8601 text, bytes are base64 text. `resultSetHandle` is `0` when no rows are left to fetch.

## Commands

### `login`

`{"command": "login", "protocolVersion": 1, "database": "rewind-bank", "user": "teller", "password": "..."}`, with
`accessToken` instead of `password` for a Keycloak token, or `clientId` and `clientSecret` instead of `user` and
`password` for a client's secret, which the gateway exchanges for the client's token. `clientName`, `clientVersion`,
and `driverName` are optional; the gateway's log names them for the operator, and `clientName` becomes the database
session's application name (PostgreSQL's `pg_stat_activity.application_name`), as with the database's own driver. A `database` that is not a configured
reference uses the default reference. Answers `{"protocolVersion": 1, "provider": "postgresql", "sessionId": "..."}`.
An unknown `protocolVersion` is refused with `E-SGC-51`, a refused token with `E-SGC-34`.

### `execute`

`{"command": "execute", "sqlText": "SELECT ...", "fetchSize": 1000}`. Answers
`{"resultType": "resultSet", "resultSet": {...}}` with at most `fetchSize` rows (1000 by default), or
`{"resultType": "rowCount", "rowCount": 1}`.

### `executeBatch`

`{"command": "executeBatch", "sqlTexts": ["INSERT ...", "INSERT ..."]}`. Answers `{"rowCounts": [1, 1]}`.

### `createPreparedStatement`

`{"command": "createPreparedStatement", "sqlText": "UPDATE ... WHERE id = ?"}`. Answers `{"statementHandle": 1}`.

### `executePreparedStatement`

`{"command": "executePreparedStatement", "statementHandle": 1, "parameters": [[75, 10]], "fetchSize": 1000}`: one list
of parameters runs once and answers as `execute` does; several run as a batch and answer `{"rowCounts": [...]}`.
A value that JSON cannot carry with its type is an object of `type` and `value` text, bound as the database's driver
binds that type: `{"type": "DATE", "value": "2026-12-08"}`, with `TIME`, `TIMESTAMP`, `TIMESTAMP_WITH_TIMEZONE`
(ISO 8601), `BINARY` (base64), `UUID`, and `DOUBLE` or `REAL` for `NaN` and `Infinity`; an unknown type or a value
that does not parse is passed on as text.

### `closePreparedStatement`

`{"command": "closePreparedStatement", "statementHandle": 1}`.

### `fetch`

`{"command": "fetch", "resultSetHandle": 1, "numRows": 1000}`. Answers `{"resultSet": {...}}` with the next rows; the
result closes when its last rows were fetched. An unknown handle is refused with `E-SGC-55`. A client may send the
next fetches of a result before the answer of the one before has come, so that the answers travel while it reads; each
is answered in order, at once when the gateway already read its chunk ahead, and a fetch sent after the result's last
rows is refused like an unknown handle.

### `closeResultSet`

`{"command": "closeResultSet", "resultSetHandle": 1}`.

### `cancel`

`{"command": "cancel"}` asks the database to cancel the statement that runs now; the statement answers with the
database's error, such as SQLSTATE `57014`.

### `getAttributes`

`{"command": "getAttributes"}`. Answers `{"attributes": {"autocommit": true, "currentSchema": "public",
"readOnly": false}}`.

### `setAttributes`

`{"command": "setAttributes", "attributes": {"autocommit": false, "currentSchema": "accounts", "readOnly": true}}`;
each attribute may be left out. The current schema is set first, so that a rollback of the transaction that follows
keeps it. `readOnly` makes the client's own transactions read-only, as PostgreSQL's driver does; a statement in
autocommit stays writable (ADR-187), and a provider without read-only sessions refuses `true` with `E-SPI-5`. Answers
the attributes as `getAttributes` does.

### `commit`

`{"command": "commit"}`.

### `rollback`

`{"command": "rollback"}`.

### `getMetadata`

`{"command": "getMetadata", "metadataType": "tables", "schemaPattern": "accounts"}`, with `metadataType` `schemas`
(`catalog`, `schemaPattern`), `tables` (`catalog`, `schemaPattern`, `tablePattern`, `types`), `columns` (`catalog`,
`schemaPattern`, `tablePattern`, `columnPattern`), `primaryKeys` (`catalog`, `schema`, `table`), or `types`. Answers
`{"resultSet": {...}}` with the columns of JDBC's `DatabaseMetaData`.

### `disconnect`

`{"command": "disconnect"}` closes the session and the connection with the close status 1000.

## Malformed messages

A message that is no JSON object with a known `command`, or that lacks a field its command needs, is answered with
SQLSTATE `08P01` and `E-SGC-54`; the session goes on.
