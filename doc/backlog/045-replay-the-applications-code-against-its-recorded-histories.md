# Replay the Application's Code Against Its Recorded Histories

**Milestone:** OS-2

## Goal

Make the code of an application written with Domain-Driven Composer replayable, not only its state: every execution
step (a command handler, a process step, a policy) can run again against the recorded event history. A developer runs
a new version of the code against the recorded histories before it is deployed and sees where it would decide
differently, and an analyst sees which events and which version of the code led to an outcome (maintainer, 2026-12-11:
"make the code, which is written with ddc replayable").

Builds on what OS-1 already makes replayable: the state (`prove-replay-determinism-on-generated-histories`, ADR-99),
process managers (`coordinate-aggregates-with-process-managers-that-are-safe-to-replay`, ADR-102), new process versions
(`evolve-business-processes-without-breaking-running-instances`, ADR-174), and corrections
(`preview-a-correction-before-applying-it`, ADR-74).

## Design (proposed, to be confirmed with the maintainer)

* **Each event names the command and the code that decided it:** beside the record source of
  `record-the-source-of-every-event`, the event's metadata names the command (its type and ID, the causation ID of
  ADR-90), its handler, and the application's code version (the build's version and commit), so a history says which
  command and which code wrote each step.
* **A replay check before a deployment:** a build step and a command run the new version's handlers on recorded
  histories (all of them, a sample, or the streams named): for each step it gives the recorded command to the new code
  and compares the events it would append with the recorded ones. A difference is reported per stream, step, and
  event, as a compatible change (the new version decides the same), a deliberate change (declared, like an upcast,
  ADR-73), or a divergence the build refuses.
* **Replayable code only:** a handler reads time, random values, and identifiers only from the framework, which records
  them with the step, so that a replay gets the same values; an architecture test refuses `Instant.now()`,
  `UUID.randomUUID()`, `Random`, and calls to outside systems in handlers, which go through skipped-on-replay handlers
  (ADR-102) and compensations (ADR-175).
* **Investigate an outcome:** for a state row, the chain of commands, events, handlers, and code versions that produced
  it, as of any time, through SQL and the generated repository.
* **A decision to record:** a new ADR, proposed with this issue, for "every execution step is replayable against its
  recorded history"; it covers `constr~event-sourcing-integrity~1`.
* **Stored elements** (`derive-the-domain-model-from-acceptance-criteria`, not written yet): the event metadata gains
  `command`, `handler`, and `codeVersion`, and each step's recorded inputs (time, random values, identifiers); deployed event tables
  get them by expand and contract (`upgrade-a-deployed-domain-model`), with older events reporting them as unknown.
* **Security:** touches `data_at_rest_pii_and_local_persistence.md` (a replay check reads recorded histories, personal
  data included) and `accountability_compliance_and_auditability.md` (the chain behind an outcome); new threat: a replay
  check that copies customer data out of the installation, mitigated by running the check inside the installation,
  read-only, with reports that name streams and steps but carry no payload values, and by honouring forgotten personal
  data (`forget-personal-data-in-an-append-only-log`).
* **Checked at recovery too:** an instance recovered in the same code version compares the steps its code would take with
  the recorded ones, and a difference parks it as a dead letter (ADR-111, T2).
* **Replayed in every check from phase 3 on:** the demo's histories and the generated histories of ADR-99 are fixtures
  of the repository, replayed by the local check, so a pull request sees a changed decision at once (T8).
* **Interceptors:** the framework's interceptors fill the handler, the code version, and the trace context (ADR-200,
  T10).
* **A receipt per command, refusals included (H1):** each command records its outcome (the IDs of its events, or the
  error code of its refusal) and its code version, so the replay check also shows what a new version would accept that
  the old one refused.
* **Trace one command (H3):** `trace(commandId)` runs one recorded command again on the state just before it, from the
  nearest snapshot (ADR-110), and the interceptors (ADR-200) report the state it read and the rule that decided.
* **Code versions are activated at a log position, and kept (H4, C1):** activating a code version is a committed event
  (ADR-196) at a position, every instance switches there, and an instance below the activated version refuses commands
  with an error code; each version's artifacts stay retrievable by version and build signature, so an audit runs a
  January command with January's rules (amend ADR-174).
* **Simulate a command (H8):** `simulate(command)` returns the receipt and the events without committing; the replay
  check and the teller's preview are built on it.

## Dependencies

* `record-the-source-of-every-event`
* `prove-replay-determinism-on-generated-histories`
* `coordinate-aggregates-with-process-managers-that-are-safe-to-replay`
* `evolve-business-processes-without-breaking-running-instances`

## Demo Slice (Rewind Bank)

Before a new overdraft rule is deployed, the replay check runs it on last month's accounts and lists the three
withdrawals it would have refused; the analyst then shows, for one account balance, the events and the code version
that produced it.

## Acceptance Criteria

* A new version that decides the same passes the replay check; one that decides differently is reported per stream,
  step, and event, and the build refuses it unless the change is declared.
* Every new event names its command, handler, and code version.
* A handler that reads the clock, a random value, or an outside system directly fails the architecture test.
* Replaying a step gives the time, random values, and identifiers it recorded.
* For a state row, the chain of commands, events, handlers, and code versions behind it is queryable as of any time.
* The replay check's report carries no payload values, and it runs inside the installation.
* The demo slice works at its test level.

## Tasks

- [ ] Propose and promote the ADR, with its architecture test.
- [ ] Add the command, the handler, the code version, and the recorded inputs to the event metadata, with the upgrade of deployed
  tables.
- [ ] Write the replay check, its build step, and its report.
- [ ] Write the investigation of an outcome.
- [ ] Add the threat to the security assessment with its decision.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence.

## Trace Targets

* constr~event-sourcing-integrity~1

## Planning Audit

Overall: PENDING

Sources read: none yet; the first workflow step of this issue completes the audit.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PENDING | | |
| trace-targets-exist | REQUIRED | PENDING | | |
| dependencies-done | REQUIRED | PENDING | | |
| open-questions-resolved | REQUIRED | PENDING | | |
| scope-stays-in-bounds | FLAG | PENDING | | |
| failure-paths-tested | FLAG | PENDING | | |
| events-stay-the-source-of-truth | FLAG | PENDING | | |
| built-as-the-gateways-own-client | FLAG | PENDING | | |
| quality-goals-reachable | FLAG | PENDING | | |
