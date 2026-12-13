---
name: question-the-architecture-against-the-quality-goals
description: Keep the quality goals of OS-2 in front of every OS-2 design decision - for each goal a change touches, ask whether the current architecture can reach its target on its load profile, give the evidence or the estimate, and when it cannot, propose alternative improvements with their tradeoffs as proposed ADRs for the maintainer. Use when planning, auditing, designing, or implementing an OS-2 issue, when writing or changing an ADR or constraint that OS-2 work depends on, in every gap review and pre-merge audit of OS-2 work, when reviewing reference material about performance, scaling, buffering, logs, or storage, and when the user asks whether the architecture can meet a quality goal.
argument-hint: "[<backlog issue> | <ADR> | <design change> | all]"
---

# Question the Architecture Against the Quality Goals

A client of the gateway expects at least the quality goals of Kafka, PostgreSQL, and S3 object storage, and more; these
tools are yardsticks, not components (maintainer, 2026-12-10). The quality goals are defined for OS-2, after OS-1, in
backlog issue `042-define-and-prove-the-products-quality-goals-on-load-profiles` and, once it is implemented, as
`req~` items in `doc/design/domain/requirements/quality/` and `constr~` items in `doc/design/constraints.md`, with
their load profiles and baseline in `doc/design/quality/`. This skill keeps every OS-2 design honest against them: a
goal is never assumed to be reachable, it is argued, measured, or reported as at risk.

## When it runs

| Situation | What it does |
|---|---|
| Planning, gap review, or planning audit of an OS-2 issue (`manage-issues`, `merge-current-pr` step 4, `implement-issue` step 2) | the full review below, recorded in the issue's changeset |
| An ADR or constraint that OS-2 work depends on is written or changed | the full review of the goals that decision touches |
| Implementing an OS-2 issue, before its design is fixed and again before the merge | the full review, updated with the measurements the issue produced |
| Reference material on performance, scaling, buffering, logs, connections, or storage (`review-reference-material`, `read-this-chapter`) | the goals the material touches, as gaps of the report |
| OS-1 work | one line only: does the change make an OS-2 goal impossible or much harder? If so, report it to the maintainer; never pull OS-2 work into OS-1 (build order in `AGENTS.md`) |

## Steps

1. **Collect the goals the change touches.** Read issue 042 (or the `quality` requirements and constraints once they
   exist), the load profiles, and the baseline. List each goal the change can move: its ID, yardstick, load profile,
   and target (provisional or calibrated). Typical ones: bulk ingestion, streamed reads, latency (p50, p99, p99.9),
   throughput, availability and its error budget, durability, failover, freshness, order per partition, scale-out,
   overload, buffered writes and buffered reads, parallel buffers of dynamic size, the transaction log's durability,
   integrity, speed, retention, and recovery, connections, and the batching and connection configuration.
2. **Question each goal (Socratic).** For every listed goal, answer in a few lines:
   * **Path:** which components and hops a request, a batch, or a log entry passes on the way to the goal's
     measurement point (client, Traefik, gateway instance, buffer, partition, provider, PostgreSQL, object storage,
     subscriber).
   * **Bottleneck:** the one resource that limits the goal on its load profile: a lock, a single writer, a commit per
     transaction, one object write per batch, a connection pool, memory per session, a serial executor, a network
     round trip, a coordination step between instances (ADR-52).
   * **Estimate:** a back-of-the-envelope number from that bottleneck (for example: object write latency times
     batches in flight, commits per second of one connection, Universal Scalability Law fit from `024`), and its
     source: a measurement in `doc/experiments/`, the baseline, a vendor's documented limit, or an assumption, said so.
   * **Failure:** what happens to the goal when that resource fails or is saturated: the error budget, the deliberate
     refusal, the backpressure (ADR-143), the dead letter (ADR-115 to ADR-118).
   * **Verdict:** `reachable` (evidence or a clear margin), `at risk` (estimate near the target or only an assumption),
     or `not reachable` (the estimate misses the target with the current architecture).
3. **For `at risk` and `not reachable`, propose alternatives.** Give two or three improvements, ordered by how little
   they change: a configuration or default (batch size, flush interval, pool size, number of parallel buffers); a
   design change inside the current ADRs (more partitions, pipelining, parallel flushes, group commit, a cache with a
   source of truth elsewhere); a new or changed ADR (another write path, another log format, another storage tier).
   For each: the expected effect on the estimate, its cost (operations, complexity, consistency, security, money), the
   ADRs and backlog issues it touches, and the measurement that would confirm it. Never weaken a target to make a
   verdict pass: a target changes only with the maintainer.
4. **Make it traceable.** A confirmed alternative that is a general decision becomes an ADR with `Status: proposed`
   that covers the quality goal (`AGENTS.md`, "Traceable decisions"); a missing measurement becomes a task or a backlog
   issue (`create-backlog-issue`, only after confirmation). A goal that stays `at risk` gets a row in
   `doc/design/risks_and_technical_debt.md` with its owner issue. An assumption a database or storage contradicts goes
   to `doc/design/postgresql_database_issues.md` (`document-database-issue`).
5. **Record the result** in the changeset as `## Quality Goal Review`: one row per goal, and wait for the maintainer's
   confirmation before changing the backlog, an ADR, or a target.

## Report

```text
Quality goal review: REACHABLE | AT RISK | NOT REACHABLE
```

| Goal | Load profile and target | Bottleneck | Estimate and source | Verdict | Alternative (effect, cost, owner) |
|---|---|---|---|---|---|

Keep it short: only the goals the change touches, one line per column. Distinguish measurements, documented limits,
estimates, and assumptions. Report credible counterarguments and the uncertainty of every estimate.

## Do not

* call a goal reachable without a measurement, a documented limit, or a written estimate;
* lower, drop, or postpone a target, or reorder the backlog, without the maintainer;
* pull OS-2 work into OS-1, or add infrastructure an ADR rejected without proposing a new ADR first;
* name the reference project or other projects in the repository (Kafka, PostgreSQL, and S3 are named as yardsticks in
  the quality goals, maintainer, 2026-12-10).

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.
