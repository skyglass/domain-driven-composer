# GH-78 Steady the Readiness and Raft Rejoin Tests

**Milestone:** OS-1

## Goal

Two tests failed under load in the pre-merge checks of GH-70 and passed when run alone (plan review of GH-70,
maintainer, 2026-12-16):

* `GatewayApplicationIT.answersReadinessOverCleartextHttp2` asks for readiness about 2.5 s after the start and gets
  `503`, because readiness stays out of service until the instance group knows a leader.
* `RatisInstanceGroupTest.aPeerThatLostItsStorageRejoinsAsAListenerAndCatchesUp` waits 10 s for the rejoin.
* `GatewayApplicationIT.publishesTheOpenApiDocumentWithTheProblemDetailsSchema` got an HTTP/2 stream reset beside the
  Cucumber JVM at a load average of 13 (pre-merge check of GH-76, G2).

A test that fails without a defect hides the one that fails with a defect.

## Design (gap review confirmed by the maintainer, 2026-12-16)

* The readiness test waits until the instance group knows a leader, bounded by the group's election timeout plus 5 s,
  instead of asking once, and fails with the readiness body, so a gateway that never becomes ready still fails and
  says why (G4).
* The OpenAPI request's HTTP/2 client retries a reset stream once, so a real failure still fails (G2).
* **The Cucumber harness's health check** asks once right after the start too; it waits the same bound (Q3, maintainer,
  2026-12-16).
* **Short intervals instead of long waits (maintainer, 2026-12-17):** the tests' instances elect themselves after
  300 ms and apply every 100 ms (production's defaults are 1 s each), so the waits bound by them stay short: readiness
  and health about 5 s, the apply of 200 deposits 10 s, failing with how many deposits arrived, and the rejoin 6 s.
* **A peer that lost its storage (found by the runs under load, maintainer, 2026-12-17):** it rejoined under the same
  peer ID by changing its role to listener, so the leader kept what it had replicated to that peer before the loss,
  resumed from there, and the empty log refused every entry: the listener never caught up. The peer now leaves the
  group before its server starts, so the leader forgets it, joins again as a listener once its server runs, and votes
  again once it applied the configuration that made it a listener; both steps are retried until they succeed. Its
  promotion had been tried once, and waited for index 0, the index the configuration's reply carries.
* Each test JVM's apply ends only registrations it can apply: a configuration database per test JVM, or no
  registration check where no apply login is configured; find out first whether another JVM's registrations, which
  the registration check of GH-76 opens apply sessions for, add to the readiness flake (G5). Finding: they do not; in
  one Maven run the test JVMs never overlap, and the application test's JVM ended no registration in 10 runs, so no
  production change (maintainer, 2026-12-16).
* The rejoin test waits a bound taken from the group's election and request timeouts, not a fixed 10 s.

## Dependencies

* none

## Acceptance Criteria

* The tests pass 10 times in a row each, with the Cucumber suite, while a load generator holds the load average at
  about 13 (G3; two Maven runs at once are not allowed, so the load comes from outside Maven, maintainer, 2026-12-16).
* No wait is longer than its bound when the behavior it checks is broken.
* A peer that lost its storage catches up and votes again, also under load.

## Tasks

- [x] Change the waits and the retry, and run each test 10 times under load.
- [x] Fix the rejoin of a peer that lost its storage.
- [x] Run `scripts/local-ci.sh --affected`.

## Trace Targets

* dsn~web-server-jetty-behind-traefik~1 (the readiness test, G1)
* dsn~openapi-from-javadoc~1 (the OpenAPI test; the rejoin test carries no tag)
* dsn~raft-groups-coordinate-the-gateway~1 (the rejoin of a peer that lost its storage)

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| The tests pass 10 times in a row each under a load average of about 13 | 10 runs of `RatisInstanceGroupTest`, `GatewayApplicationIT`, and `GatewayCucumberIT` (145 scenarios), 6 busy processes beside them, load average 9.2 to 17.4: all passed, 2026-12-17 | Verified |
| No wait is longer than its bound when the behavior is broken | readiness and health: `await().atMost(electionTimeout + 5 s)`, failing with the body; OpenAPI: one retry of a reset stream, a second reset fails; 200 deposits: 10 s, failing with how many arrived; rejoin: `InstanceGroupPeers.REJOIN_TIMEOUT` (6 s) | Verified |
| A peer that lost its storage catches up and votes again, also under load | `RatisInstanceGroupTest.aPeerThatLostItsStorageRejoinsAsAListenerAndCatchesUp` 10 of 10 at a load average of 6.8 to 14.1 (before the fix 3 of 10 failed after 30 s); `scn~operations.instance-leader-elector-lets-a-peer-that-lost-its-storage-catch-up-before-it-votes` in every run; `retriesARejoinStepAfterItsFailuresUntilItSucceeds`, `stopsRetryingARejoinStepOnceThePeerStopped`, `takesARefusedConfigurationChangeAsTheRejoinStepsFailure` | Verified |

Checks, 2026-12-17: `scripts/local-ci.sh --affected`: verify, project files, workflow lint, secret scan, and the JDK 27
build passed; the coverage gate failed at 83.5% of `RatisInstanceGroup`, fixed by merging the two retry loops into one
tested helper and testing the applied index and a leadership transfer: 90.5%; Grype without findings. Security: no
new threat; a peer that lost its storage still cannot vote before it caught up.

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, the two trace targets of the gap review, ADR-48 and ADR-49 of the reference
project (rejoin and readiness), `RatisInstanceGroup`, `InstanceGroupStateMachine`, the three tests and their logs under
load.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | each criterion has a test and a measured run | |
| trace-targets-exist | REQUIRED | PASS | G1 fixed: the decisions the tests prove | |
| dependencies-done | REQUIRED | PASS | none | |
| open-questions-resolved | REQUIRED | PASS | G1 to G5 and Q1 to Q3 confirmed by the maintainer | |
| scope-stays-in-bounds | FLAG | PASS | the rejoin fix is in scope: "fix all in this pr" (maintainer, 2026-12-17) | |
| failure-paths-tested | FLAG | PASS | a refused change, a failed step, a stopped peer | |
| scales-without-architecture-change | FLAG | PASS | | |
| events-stay-the-source-of-truth | FLAG | PASS | | |
| built-as-the-gateways-own-client | FLAG | PASS | | |
