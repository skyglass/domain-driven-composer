# Data Error Policy

`req~data-error-policy~2`

When an acknowledged transaction fails during apply because of its data,
one producer's bad data must not stop the other producers' writes, and
databases must never diverge silently. Every apply error must be classified
(data, schema, transient, timeout, authorization, fenced, or unknown). A
transaction must be decided on the reference database before any subscriber
applies it: a data error on the reference dead-letters it for every target
and replay, the rest of its batch being applied again in order, and a
versioned write whose versions differ is refused, not dead-lettered. A
subscriber whose result differs from the reference's, by a failure only there,
a row count, or a checksum, must roll back that transaction and block the
tables it writes until they are repaired from the reference and proven equal;
a later transaction that writes or reads a blocked table waits as a whole.
Later transactions on the same partition value as a dead-lettered one must
wait behind it until it is retried or discarded. Producers must be able to
learn the outcome of each transaction.

Status: proposed

Covers:
- `feat~log-apply~1`

Needs: scn
