# Drop Asynchronous Writes Past Their Deadline

`req~drop-asynchronous-writes-past-their-deadline~1`

A client may give an asynchronous write a deadline, `/* sgc: async key='…' deadline='5 s' */`, after which it must not
reach PostgreSQL any more. The deadline is the acceptance time plus the duration, both read from the write log, so every
leader, also after a change of leader, decides the same. The apply keeps a write whose deadline passed before its apply
as a dead letter with SQLSTATE `57014` and a warning code of its own, applies nothing of it, and goes on with the rest
of its batch; `SHOW GATEWAY OUTCOME` shows it. A synchronous write keeps PostgreSQL's own `statement_timeout`.

Status: draft

Covers:
- `feat~log-apply~1`

Needs: scn
