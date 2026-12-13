# GH-17 Probe PostgreSQL's OpenID Login

**Milestone:** OS-1

## Goal

Prove on real PostgreSQL 18 and Keycloak what the token login rests on, before any code depends on it: PostgreSQL 18
authenticates a connection with an OAuth bearer token through a validator module, maps its subject to a role, and lets
that role's grants decide, so the gateway can delegate authorization to the database. If the probe shows PostgreSQL
cannot do it as documented, the work stops and the maintainer decides.

## Design (proposed, to be confirmed with the maintainer)

* `pg_hba.conf` with the `oauth` method (`issuer`, `scope`, `validator`, `map`), a validator module that checks
  Keycloak's tokens (an existing one, or a small one of the product if none fits, decided from the probe), and
  `pg_ident.conf` mapping each subject to its role.
* Questions answered by tests: which token claims the validator checks (signature, issuer, expiry, audience, scope);
  whether a refresh token works; what PostgreSQL does when a session's token expires (it checks only at login, as other
  databases do?); how a refused login reads; and whether `current_user` names the mapped role.
* Every driver that `probe-which-protocol-postgresql-drivers-speak` found offering OAUTHBEARER logs in with a real
  token of the shared Keycloak (`KeycloakFixture`), through its recording proxy, and the messages it sends are
  recorded (maintainer, 2026-12-08: as the reference setup tested every driver with Keycloak).
* **Further questions (maintainer, 2026-12-08):**
  * **Managed databases:** which managed services (Amazon RDS, Cloud SQL, Azure Database for PostgreSQL) let a customer
    load a validator module (`constr~managed-postgresql-supported~1`); the answer decides what
    `log-in-with-an-openid-token-through-the-postgresql-protocol` reports when none is loaded.
  * **Audience:** which `aud` the validator requires, given that Keycloak's access tokens carry `account` by default,
    and whether the realm `ddc` needs an audience mapper for the database (`config/keycloak/realm-ddc.json`).
* **How each driver gets its token:** pgx from a token callback fed by `KeycloakFixture`; `psql` and psycopg through
  libpq's device authorization flow, whose user code the test approves through Keycloak's login form; if that cannot be
  automated reliably, it is a database issue, and `psql` is tested once by hand with the result recorded.
* **The validator is chosen by criteria:** it verifies the signature through the issuer's JWKS with key rotation, and
  the issuer, expiry, audience, and scope; its license is compatible; it builds for PostgreSQL 18; it is maintained.
  Otherwise the product writes a small one. It ships with the PostgreSQL provider's distribution (ADR-151).
* The image: `postgres:18` with the validator built in a test image of its own, built once and tagged by the hash of its
  Dockerfile, so later runs and test JVMs reuse it.
* Results to `doc/experiments/postgresql-openid-login.md` and `doc/design/postgresql_database_issues.md`.
* **The validator (maintainer, 2026-12-08):** Percona's `pg_oidc_validator` (Apache-2.0): it verifies the signature by
  `kid` from the issuer's JWKS, the issuer, the expiry, and the scope, but not the audience, so the realm `ddc` gets a
  database-only scope (`ddc-database`) that only clients allowed to log in to the database receive; a token without it
  is refused, and the probe proves that. A validator that hands decisions to Keycloak's policies is rejected (ADR-145).
* **First, TLS proven in both directions (maintainer, 2026-12-08, high priority):** before the token login, the test
  environment gets its own CA (`TestCertificateAuthority`), the shared PostgreSQL accepts TLS only with its certificate
  (ADR-35), and `DriverProtocolProbeIT`'s `verified` mode proves the way from every driver to PostgreSQL and back with
  `verify-full` on both sides, and the refusal of a wrong CA or host name (ADR-161).

## Dependencies

* `share-a-real-keycloak-and-vault-in-the-test-environment`
* `probe-which-protocol-postgresql-drivers-speak`

## Demo Slice (Rewind Bank)

`bank-app`'s service account logs into PostgreSQL directly with its Keycloak token, as the role `bank_app`.

## Acceptance Criteria

* The shared PostgreSQL refuses plain text and is verified with `verify-full` (`SharedTestDatabaseIT`), and the
  `verified` mode of `DriverProtocolProbeIT` passes for the JDBC driver, psycopg, pgx, and `psql`, with a wrong CA and a
  wrong host name refused.
* Each question has its answer backed by a test (`PostgresqlOpenidLoginProbeIT`, `ReverseProxy` because it starts its own PostgreSQL, and `Slow`).
* Each driver that offers OAUTHBEARER logs in with a real Keycloak token, and its messages are recorded.
* The validator module and the image are decided with the maintainer, by the criteria of the design.
* The experiment answers which managed services allow a validator, and which audience the validator requires.
* A second run of the probe reuses the validator image instead of building it again.
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [x] Create the test CA, make the shared PostgreSQL TLS-only with its certificate, and prove the `verified` mode of
      `DriverProtocolProbeIT` (2026-12-08).
- [x] Build the test image with the validator; write the probe tests.
- [x] Write the experiment document and the database issues found.
- [x] Run the product discovery review before committing a visible change.
- [x] Run the probe and the trace; record the acceptance evidence.

## Trace Targets

* dsn~pluggable-openid-provider~1

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| The shared PostgreSQL refuses plain text and is verified with `verify-full`, and the `verified` mode of `DriverProtocolProbeIT` passes for every driver, with a wrong CA and host name refused | `SharedTestDatabaseIT` (5 tests) and `DriverProtocolProbeIT` (`verified` mode), run locally on 2026-12-08 after the test CA added the Keycloak host name; `DriverProtocolProbeIT` passed in 157 s | Verified |
| Each question has its answer backed by a test (`PostgresqlOpenidLoginProbeIT`, `ReverseProxy`, `Slow`) | `PostgresqlOpenidLoginProbeIT.answersWhatATokenLoginRestsOn`, 11 cases, passed locally on 2026-12-08 in 117 s; answers in `doc/experiments/postgresql-openid-login.md` | Verified |
| Each driver that offers OAUTHBEARER logs in with a real Keycloak token, and its messages are recorded | pgx (token callback, `bank-app`), `psql` 18.7 and psycopg 3.2.6 (device flow of `ddc-console`, approved as ben by `KeycloakFixture.approveDevice`, itself proven by `KeycloakFixtureIT.aPersonApprovesADeviceCodeAndTheConsoleGetsATokenForTheDatabase`); the recordings in `target/postgresql-openid/results.md`, summarized in the experiment | Verified |
| The validator module and the image are decided with the maintainer, by the criteria of the design | Percona's `pg_oidc_validator` 1.1.0 (commit `ba9c4cb`) in `postgres:18`, confirmed by the maintainer on 2026-12-08; ADR-61 names it, ADR-164 answers its missing audience check | Verified |
| The experiment answers which managed services allow a validator, and which audience the validator requires | `doc/experiments/postgresql-openid-login.md`, "Managed services" and "Answers" (no audience, DB-3) | Verified |
| A second run of the probe reuses the validator image instead of building it again | `ddc-test-postgresql-openid:5b9eda9b9cb479b0`, built at 03:25 on 2026-12-08, served the four later runs without a build (`PostgresqlOpenidImage`) | Verified |
| The demo slice's documents or generated artifacts exist and are traced | case `bank-app`: `bank-app`'s service account logs in with its token as `bank_app`; the experiment informs `dsn~pluggable-openid-provider~1` and `dsn~database-only-scope-for-token-logins~1`, both traced | Verified |

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, this changeset, `doc/experiments/driver-protocol.md`, `doc/design/postgresql_database_issues.md`,
`doc/design/constraints.md` (`constr~managed-postgresql-supported~1`), `doc/design/architecture_decisions.md`
(ADR-58, ADR-61, ADR-145, ADR-151, ADR-161), `doc/changesets/0.1.1/031-log-in-with-an-openid-token-through-the-postgresql-protocol.md`,
`doc/changesets/0.1.1/015-probe-which-protocol-postgresql-drivers-speak.md`.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion has its test or experiment row; trace target `dsn~pluggable-openid-provider~1` | |
| trace-targets-exist | REQUIRED | PASS | `dsn~pluggable-openid-provider~1` exists | |
| dependencies-done | REQUIRED | PASS | GH-13 and GH-15 are completed | |
| open-questions-resolved | REQUIRED | PASS | Gap review R1 to R5 confirmed (maintainer, 2026-12-08) | |
| scope-stays-in-bounds | FLAG | PASS | A probe: no production code; the gateway's behavior stays with 013 | |
| failure-paths-tested | FLAG | PASS | Expired, wrong-audience, and unmapped tokens are questions with tests | |
| scales-without-architecture-change | FLAG | PASS | PostgreSQL validates; no state in the gateway | |
| events-stay-the-source-of-truth | FLAG | PASS | No state of the gateway is added | |
| built-as-the-gateways-own-client | FLAG | PASS | No lifecycle is added | |
