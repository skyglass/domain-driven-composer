# Global Transactions Keep the Acknowledgement Order

`req~global-transactions-keep-acknowledgement-order~2`

A transaction that goes to the global log must be applied after every
partitioned transaction that was acknowledged before it was accepted and that
writes a table in its table lock set, on any instance and in any partition
bucket, without relying on a shared clock. It must not wait at apply for
partitioned transactions on other tables. An unavailable bucket must delay such
a transaction, and must not refuse it. Every global entry
the transaction log writes itself must be applied after every partitioned transaction
acknowledged before it, whatever its tables (schema
change, settings, delegation, dead-letter, and skip entries), and for every
statement delegated directly to the database after a drain. If the transaction log
cannot establish that order for an entry it writes itself within a time limit, it must append nothing and
answer that the request can be retried safely.

Status: proposed

Covers:
- `feat~transaction-log~1`

Needs: scn
