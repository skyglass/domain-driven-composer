# Resolve a Transaction Partition

`req~resolve-transaction-partition~1`

For a logged transaction, the gateway resolves one ordered partition value
from configured journal partition columns, or `null` when the table or its
statements cannot safely provide one. A `null` value selects the global log.
Defaults and routing are specified separately so the resolution rule remains
stable while later deliveries add bucket execution.

Status: proposed

Covers:
- `feat~write-intake~1`

Needs: scn
