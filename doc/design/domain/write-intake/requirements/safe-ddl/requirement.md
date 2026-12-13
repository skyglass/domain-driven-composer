# Safe DDL

`req~safe-ddl~5`

The service must reject DDL that a producer sends through it; a statement a client explicitly runs on its own objects on the reference alone follows `req~explicit-reference-execution~1`. A schema change is a migration its schema's owner uploads, which the service runs on the reference
database, and every target must run the same versions of those scripts between the
same two entries of the log, and prove it with its own migration history. A migration must never make a transaction
acknowledged before it fail. Every replicable virtual schema must have an owner before it accepts writes. A client on an older release keeps working; it adopts a newer release only by being redeployed with it, and a client built for a release that is not applied yet waits for it.
A failed migration must stop only the target where it failed, and administrators must see what to do.

Status: proposed

Covers:
- `feat~write-intake~1`

Needs: scn
