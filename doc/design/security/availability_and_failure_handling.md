# Availability and Failure Handling

Yes. The gateway stands between clients and their database, so its failures are theirs.

## Main Threats

None recorded yet; see the open threats below.

## Required Controls

* fail closed, and keep what can work running when a dependency is down

## Mitigations

No threat recorded yet.

## Residual Risk and Open Threats

* Open: the threats to availability (`define-degraded-operation-when-a-dependency-is-unavailable`, `write-the-threat-model`).
