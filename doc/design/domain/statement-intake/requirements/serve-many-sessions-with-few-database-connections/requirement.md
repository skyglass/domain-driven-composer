# Serve Many Sessions with Few Database Connections

`req~serve-many-sessions-with-few-database-connections~1`

The gateway must serve many client sessions in parallel with a bounded number of database connections per login identity, reused between transactions with their session state reset, so that the database serves more clients than it has connections; a token login must stay transparent: the pooled connections of a subject run as its mapped role and are closed when its tokens are no longer valid.

Status: proposed

Covers:
- `feat~statement-intake~1`

Needs: scn
