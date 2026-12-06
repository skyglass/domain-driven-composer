# Evolve the Domain Model Without Breaking Older Clients

`req~evolve-the-domain-model-without-breaking-older-clients~1`

A change of the domain model must never break a client that still sends an older version of an event or a command: the build compares the new domain schema with the previous one and refuses a breaking change that has no declared upcast, and a repository loads every older event version as the current one.

Status: proposed

Covers:
- `feat~composition~1`

Needs: scn
