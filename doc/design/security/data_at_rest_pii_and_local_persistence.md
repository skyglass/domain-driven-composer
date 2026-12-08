# Data at Rest, PII, and Local Persistence

Yes. The configuration database, the transaction logs in object storage, and the clients' event tables hold data at rest, personal data among it.

## Main Threats

None recorded yet; see the open threats below.

## Required Controls

* let personal data be forgotten (`constr~personal-data-can-be-forgotten~1`)
* list every place that writes a file (`CustomerDataInventoryArchitectureTest`)

## Mitigations

No threat recorded yet.

## Residual Risk and Open Threats

* Open: the threats of data at rest (`write-the-threat-model`, `forget-personal-data-in-an-append-only-log`).
