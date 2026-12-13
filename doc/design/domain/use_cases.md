# Use Cases

Every use case of every bounded context, with the global process that runs it. Each context's `use_cases.md` holds its OpenFastTrace items.

| Bounded context | Use case | Actor | Process |
|---|---|---|---|
| [Composition](composition/use_cases.md) | `domain-schema-compiler` | Developer | `bp~build-and-run-an-event-sourced-application~1` |
| [Composition](composition/use_cases.md) | `aggregate-model-generator` | Developer | `bp~build-and-run-an-event-sourced-application~1` |
| [Composition](composition/use_cases.md) | `aggregate-table-generator` | Developer | `bp~build-and-run-an-event-sourced-application~1` |
| [Composition](composition/use_cases.md) | `event-history-guard` | Client application, DBA | `bp~build-and-run-an-event-sourced-application~1` |
| [Composition](composition/use_cases.md) | `state-rebuilder` | Client application, Administrator | `bp~build-and-run-an-event-sourced-application~1` |
| [Composition](composition/use_cases.md) | `aggregate-saver` | Client application | `bp~build-and-run-an-event-sourced-application~1` |
| [Composition](composition/use_cases.md) | `aggregate-loader` | Client application | `bp~build-and-run-an-event-sourced-application~1` |
| [Composition](composition/use_cases.md) | `event-source-recorder` | Client application, Analyst | `bp~build-and-run-an-event-sourced-application~1` |
| [Composition](composition/use_cases.md) | `aggregate-linker` | Client application, Analyst | `bp~build-and-run-an-event-sourced-application~1` |
| [Composition](composition/use_cases.md) | `link-effectivity-tracker` | Client application, Analyst | `bp~build-and-run-an-event-sourced-application~1` |
| [Composition](composition/use_cases.md) | `point-in-time-table-builder` | Analyst, Service instance | `bp~build-and-run-an-event-sourced-application~1` |
| [Composition](composition/use_cases.md) | `repository-query-runner` | Client application | `bp~build-and-run-an-event-sourced-application~1` |
| [Composition](composition/use_cases.md) | `event-processor-replayer` | Client application | `bp~build-and-run-an-event-sourced-application~1` |
| [Composition](composition/use_cases.md) | `aggregate-state-reader` | Analyst | `bp~build-and-run-an-event-sourced-application~1` |
| [Composition](composition/use_cases.md) | `channel-event-publisher` | Client application, Channel consumer | `bp~build-and-run-an-event-sourced-application~1` |
| [Composition](composition/use_cases.md) | `domain-schema-evolution-checker` | Developer | `bp~build-and-run-an-event-sourced-application~1` |
| [Composition](composition/use_cases.md) | `event-upcaster` | Client application | `bp~build-and-run-an-event-sourced-application~1` |
| [Composition](composition/use_cases.md) | `process-manager-runner` | Client application, Service instance | `bp~build-and-run-an-event-sourced-application~1` |
| [Composition](composition/use_cases.md) | `replay-guard` | Client application | `bp~build-and-run-an-event-sourced-application~1` |
| [Composition](composition/use_cases.md) | `parallel-writer` | Client application, Service instance | `bp~build-and-run-an-event-sourced-application~1` |
| [Composition](composition/use_cases.md) | `consumer-group-coordinator` | Client application, Service instance | `bp~build-and-run-an-event-sourced-application~1` |
| [Composition](composition/use_cases.md) | `read-model-generator` | Client application, Analyst | `bp~build-and-run-an-event-sourced-application~1` |
| [Composition](composition/use_cases.md) | `snapshotter` | Client application, Service instance | `bp~build-and-run-an-event-sourced-application~1` |
| [Composition](composition/use_cases.md) | `actor-host` | Client application, Service instance | `bp~build-and-run-an-event-sourced-application~1` |
| [Composition](composition/use_cases.md) | `deadline-scheduler` | Client application, Service instance | `bp~build-and-run-an-event-sourced-application~1` |
| [Composition](composition/use_cases.md) | `dead-letter-router` | Client application, Administrator, Service instance | `bp~build-and-run-an-event-sourced-application~1` |
| [Composition](composition/use_cases.md) | `idempotency-guard` | Client application, Service instance | `bp~build-and-run-an-event-sourced-application~1` |
| [Composition](composition/use_cases.md) | `event-accountant` | Administrator, Service instance | `bp~build-and-run-an-event-sourced-application~1` |
| [Composition](composition/use_cases.md) | `actor-compiler` | Client application | `bp~build-and-run-an-event-sourced-application~1` |
| [Composition](composition/use_cases.md) | `dead-letter-keeper` | Client application, Administrator, Analyst | `bp~build-and-run-an-event-sourced-application~1` |
| [Composition](composition/use_cases.md) | `event-corrector` | Client application | `bp~build-and-run-an-event-sourced-application~1` |
| [Statement Intake](statement-intake/use_cases.md) | `statement-forwarder` | Client application, Analyst | `bp~build-and-run-an-event-sourced-application~1` |
| [Statement Intake](statement-intake/use_cases.md) | `message-translator` | Client application | `bp~build-and-run-an-event-sourced-application~1` |
| [Statement Intake](statement-intake/use_cases.md) | `domain-schema-publisher` | Developer, Administrator | `bp~build-and-run-an-event-sourced-application~1` |
| [Statement Intake](statement-intake/use_cases.md) | `jdbc-driver` | Client application, Analyst | `bp~build-and-run-an-event-sourced-application~1` |
| [Statement Intake](statement-intake/use_cases.md) | `connection-pooler` | Client application, Service instance | `bp~build-and-run-an-event-sourced-application~1` |
| [Statement Intake](statement-intake/use_cases.md) | `statement-router` | Client application, Analyst | `bp~build-and-run-an-event-sourced-application~1` |
| [Statement Intake](statement-intake/use_cases.md) | `statement-route-resolver` | Client application, Analyst | `bp~build-and-run-an-event-sourced-application~1` |
| [Statement Intake](statement-intake/use_cases.md) | `client-session-opener` | Client application | `bp~build-and-run-an-event-sourced-application~1` |
| [Statement Intake](statement-intake/use_cases.md) | `protocol-session-keeper` | Client application, Service instance | `bp~build-and-run-an-event-sourced-application~1` |
| [Statement Intake](statement-intake/use_cases.md) | `neutral-protocol-session-server` | Client application | `bp~build-and-run-an-event-sourced-application~1` |
| [Statement Intake](statement-intake/use_cases.md) | `database-provider-finder` | Administrator, Service instance | `bp~build-and-run-an-event-sourced-application~1` |
| [Access](access/use_cases.md) | `token-login-admitter` | Client application, DBA | `bp~build-and-run-an-event-sourced-application~1` |
| [Access](access/use_cases.md) | `grant-readiness-checker` | Service instance, DBA | `bp~build-and-run-an-event-sourced-application~1` |
| [Operations](operations/use_cases.md) | `configuration-database-migrator` | Service instance | `bp~build-and-run-an-event-sourced-application~1` |
| [Operations](operations/use_cases.md) | `gateway-actor-host` | Service instance, Administrator | `bp~build-and-run-an-event-sourced-application~1` |
| [Operations](operations/use_cases.md) | `actor-coordinator` | Client application, Service instance | `bp~build-and-run-an-event-sourced-application~1` |
| [Operations](operations/use_cases.md) | `configuration-event-recorder` | Administrator, Service instance | `bp~build-and-run-an-event-sourced-application~1` |
| [Operations](operations/use_cases.md) | `administrator-action-recorder` | Administrator | `bp~build-and-run-an-event-sourced-application~1` |
| [Operations](operations/use_cases.md) | `health-reporter` | Administrator, Service instance | `bp~build-and-run-an-event-sourced-application~1` |
| [Operations](operations/use_cases.md) | `instance-leader-elector` | Service instance, Administrator | `bp~build-and-run-an-event-sourced-application~1` |
| [Operations](operations/use_cases.md) | `error-answerer` | Administrator, Developer | `bp~build-and-run-an-event-sourced-application~1` |
| [Replication](replication/use_cases.md) | `subscriber-applier` | Service instance | `bp~build-and-run-an-event-sourced-application~1` |
| [Replication](replication/use_cases.md) | `transaction-checksum-verifier` | Service instance, Administrator | `bp~build-and-run-an-event-sourced-application~1` |
| [Replication](replication/use_cases.md) | `subscriber-promoter` | Service instance, Administrator | `bp~survive-an-outage-of-the-reference-database~1` |
