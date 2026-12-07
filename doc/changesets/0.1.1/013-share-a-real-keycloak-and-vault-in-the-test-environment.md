# GH-13 Share a Real Keycloak and Vault in the Test Environment

**Milestone:** OS-1

## Goal

Give every security test a real Keycloak with the product's own realm, and a real Vault, so that logins,
authorization, and secrets are proven against the servers that run in the demo and in production, not against stand-ins.

## Design

* **One realm file for tests and the demo:** `config/keycloak/realm-ddc.json`, with the rules of the reference setup
  the maintainer named (2026-12-07), mapped onto Rewind Bank:
  * realm roles `DDC_GATEWAY_PRODUCER`, `DDC_GATEWAY_OPERATOR`, `DDC_GATEWAY_SECURITY_ADMIN`, `DDC_GATEWAY_AUDITOR`,
    and `ddc-gateway-client` (a person allowed to log in through the wire protocol);
  * the resource-server client `ddc-gateway` with the client roles `schema-owner:<schema>`, `schema-writer:<schema>`,
    `schema-reader:<schema>`, and `schema-admin:<schema>` for the schemas of Rewind Bank's contexts;
  * the public client `ddc-gateway-ui` (authorization code with PKCE) for people, and the public client `ddc-console`
    (direct access grant) for a person's SQL tool;
  * confidential service-account clients with DPoP-bound tokens for REST producers, and without DPoP for wire-protocol
    applications: `bank-app` (`schema-owner` of `accounts` and `transfers`), `payments-feed` (`schema-writer` of
    `transfers`), `statement-worker` (`schema-reader` of `accounts`), `reporting-job` (`schema-reader` of
    `reporting`);
  * people: `ada` (security administrator and `schema-admin`), `olga` (operator), `aria` (auditor), `ben` (analyst,
    `ddc-gateway-client`), and `noel` without any role, for the refusals;
  * `ddc-gateway-admission`, a service account with `realm-management: view-users`, which checks forwarded logins
    again every admission interval;
  * access tokens of 300 s, brute-force protection, `sslRequired: external`, no self-registration, and no secret or
    private key in the file: its `${VAR}` placeholders take the secrets and passwords from the environment of
    `config/keycloak/compose.yml`, which fails when one is missing (`${VAR:?}`).
* **`KeycloakFixture`** in `ddc-test-support`: the one reused Keycloak container of the machine's tests, found by
  name, its reuse hash made of the image, the realm file, and the environment, on `ddc_test_network` under the alias
  `keycloak` with `KC_HOSTNAME=http://keycloak:8080`, so its tokens name the issuer the gateway checks. The fixture
  finds the one Keycloak by its container name and a label with the hash of its configuration (the image, the realm
  file, and the environment), under `BuildLock`, and replaces a stale one: Testcontainers' reuse hash differs between
  JVMs once a host port is exposed. It gives the placeholders test-only values derived from each name
  (`UUID.nameUUIDFromBytes`), so the configuration hash stays the same. Every container signs with a key derived from
  a fixed seed, added through the admin API, so cached signing keys stay valid when the container is created again. A
  test that needs its own subject creates an account of its own. The image, `quay.io/keycloak/keycloak:26.7.5`
  (DPoP-bound tokens), is pinned once in `compose.yml`, and `KeycloakImage` reads it from there (maintainer,
  2026-12-08: the reference setup).
* **`VaultFixture`**, written by `read-every-secret-through-secret-references-from-vault`: a Vault container (OpenBao also
  passes) with KV version 2, an AppRole login, and a policy per test; this issue puts it on `ddc_test_network` beside
  Keycloak, so a test can run the gateway with both. Tests that start it are tagged `ReverseProxy`.
* Tests that use Keycloak are tagged `Keycloak` and run in their own Failsafe group, each in two JVMs (ADR-35).

## Dependencies

* `share-one-postgresql-container-across-test-jvms`
* `read-every-secret-through-secret-references-from-vault`

## Demo Slice (Rewind Bank)

The demo's Keycloak imports `realm-ddc.json`: `bank-app`, `payments-feed`, and `statement-worker` get their tokens
from it, and Ada, Olga, Aria, Ben, and Noel log in to it.

## Acceptance Criteria

* `KeycloakRealmIT` (`Keycloak`, `Slow`) against the image the realm file pins: each service account gets a token
  with its realm and client roles; a DPoP-bound client gets only bound tokens; `noel` gets no role; a public client
  cannot use client credentials; brute-force protection locks an account after the configured failures.
* `config/keycloak/compose.yml` refuses to start without its secrets, and keeps no database, so a changed realm
  applies at the next start.
* Two JVMs that need Keycloak at once share one container: `KeycloakFixtureIT` (`Keycloak`, not `Slow`, on the reused
  container) finds one container of the fixture's name and configuration label, and `bank-app` gets a token signed
  with the pinned key.
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [x] Write `realm-ddc.json` and `config/keycloak/compose.yml`.
- [x] Write `KeycloakFixture` and put `VaultFixture` on the shared network; tag their tests `Keycloak` or
      `ReverseProxy`, whose Failsafe groups `share-one-postgresql-container-across-test-jvms` added; turn on the
      `Keycloak` group in `ddc-gateway/pom.xml` (`failsafe.keycloak-group.skip=false`).
- [x] Write `KeycloakFixtureIT` and `KeycloakRealmIT`.
- [x] Document the local Keycloak and the test groups in the developer guide.
- [x] Run the product discovery review before committing a visible change.
- [x] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Trace Targets

* dsn~shared-test-database-container~1

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| `KeycloakRealmIT` against the pinned image: each service account's token carries its realm and client roles, a DPoP-bound client gets only bound tokens, `noel` gets no role, a public client cannot use client credentials, brute-force protection locks an account | `KeycloakRealmIT` (`Keycloak`, `Slow`, 5 tests, run locally on `quay.io/keycloak/keycloak:26.7.5`: passed; the account logs in before its failures and is locked after five) (`[itest -> dsn~shared-test-database-container~1]`) | Verified |
| `config/keycloak/compose.yml` refuses to start without its secrets and keeps no database | `KeycloakRealmFileTest.composeFailsOnAMissingSecretAndKeepsNoDatabase` (every placeholder of the realm is `${NAME:?}`, `start-dev --import-realm`, no `KC_DB`); `docker compose -f config/keycloak/compose.yml config` refuses: "required variable ADA_PASSWORD is missing a value"; `theRealmHoldsOnlyPlaceholdersForSecrets` | Verified |
| Two JVMs that need Keycloak at once share one container | `KeycloakFixtureIT.twoJvmsThatNeedKeycloakShareOneContainer` (one running container of the name `ddc-test-keycloak` with its configuration label), `aServiceAccountGetsATokenSignedWithThePinnedKey`; `KeycloakFixtureTest` (the same configuration hash in every JVM, a value for every placeholder, the same pinned key in every run); the gateway's `Keycloak` Failsafe group is turned on | Verified |
| The demo slice's documents or generated artifacts exist and are traced | `config/keycloak/realm-ddc.json` with `bank-app`, `payments-feed`, `statement-worker`, `reporting-job` and Ada, Olga, Aria, Ben, Noel, run by `compose.yml` (developer guide, "Keycloak of the demo"); the trace found no defects | Verified |

The finding S4347 (a seeded random generator) is suppressed on `KeycloakFixture.pinnedKeyPair()`: the predictable key is
the point, it signs only tokens of local test containers, and `ddc-test-support` is a test-scoped dependency that never
ships (maintainer, 2026-12-08). The gateway's architecture tests leave `ddc-test-support` out of the production classes
for the same reason (`ProductionClasses.NO_TEST_SUPPORT`, maintainer, 2026-12-08).

## Planning Audit

Overall: PASS

Sources read: AGENTS.md, PLAN.md, doc/developer_guide.md, ADR-35, ADR-61, ADR-137, the changesets of GH-8 and GH-11,
`rotate-secrets-and-keys-without-a-restart`, `secure-the-administration-api-with-keycloak-roles`,
`log-in-with-an-openid-token-through-the-postgresql-protocol`, the Rewind Bank documents (`README.md`,
`context_map.md`, `event_storming.md`), `VaultFixture`, `TestNetwork`, `BuildLock`, and the reference setup's
`config/keycloak/compose.yml`, `realm-sql-gateway.json`, `KeycloakFixture`, `KeycloakImage`, `KeycloakRealmIT`, and
`KeycloakRealmFileTest`; gap review K1 to K5, revised by the reference setup (maintainer, 2026-12-08).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | every criterion names its test, all trace to `dsn~shared-test-database-container~1` | |
| trace-targets-exist | REQUIRED | PASS | ADR-35 is `draft` with `Needs: impl, utest, itest` | |
| dependencies-done | REQUIRED | PASS | GH-8 and GH-11 are complete | |
| open-questions-resolved | REQUIRED | PASS | the key rotation test moved to 001.7 (K1), secrets and the container's identity follow the reference setup (K2 to K4), the image is pinned (K5) | |
| scope-stays-in-bounds | FLAG | PASS | test infrastructure, the realm file, and the demo's Keycloak; no gateway behaviour | |
| failure-paths-tested | FLAG | PASS | a missing secret, a public client's client credentials, a token request without a DPoP proof, a role-less person, and a locked account are tested | |
| scales-without-architecture-change | FLAG | PASS | one Keycloak for every JVM of the machine, found by name | |
| events-stay-the-source-of-truth | FLAG | PASS | not affected | |
| built-as-the-gateways-own-client | FLAG | PASS | not affected | |
