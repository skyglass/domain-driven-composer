# Choose Synchronous or Asynchronous Writes in Every Client

`req~choose-synchronous-or-asynchronous-writes-in-every-client~1`

A developer must be able to choose, per transaction, a synchronous or an asynchronous write from a Java, a Python, and
a Go client with the client's usual PostgreSQL driver, through the gateway, and from Java also with `sgc-jdbc`: the
first write's leading `/* sgc: async */` or `/* sgc: sync */` comment, or the session setting `sgc.write_mode` for a
driver that does not send the comment. A synchronous write gets the database's own answer with its row count; an
asynchronous write is answered once it is durable in the write log, with a notice that names its transaction, and
`SHOW GATEWAY OUTCOME` shows it applied later; a read in the same session after an asynchronous commit sees the
write. A pooled `sgc-jdbc` connection that committed a synchronous transaction still writes its next transaction
asynchronously when that one asks for it.

Status: draft

Covers:
- `feat~write-intake~1`

Needs: scn
