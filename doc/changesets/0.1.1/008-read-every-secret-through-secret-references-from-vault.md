# GH-8 Read Every Secret Through Secret References from Vault

**Milestone:** OS-1

## Goal

Configure every secret of the gateway as a reference to where it lives, read from Vault at the moment of use, so that
no secret sits in a configuration file or an environment, and a rotation needs no restart.

## Design (proposed, to be confirmed with the maintainer)

**Error codes first (from the former backlog 003, brought forward by the maintainer, 2026-12-07):** the secret
messages need ADR-48's codes, so this issue builds them first.

* `ddc-errors`: `ErrorMessage.error(code).message(...).mitigation(...)`, and `warning` and `failure` for `W-` and
  `F-` codes; a text parameter is quoted, `{{name|uq}}` never; a message without a mitigation has no text.
* `error_code_config.yml` names each module's prefix and highest index; `ErrorCatalogTest` scans every module's sources
  and refuses an unregistered, misplaced, or duplicate code and a highest index above the codes used.
* Every message written before: `F-DDC-1` (the charset check), `E-DDC-2` (a serial queue's capacity), `E-DDC-3` (the
  purge's batch size), `W-DDC-4` (a failed job run), `W-DDC-5` (a failed serial task), `W-DDC-6` (a failed publication
  deleted after its retention).

**Secrets:**

* `SecretReference` (`env:`, `file:`, `vault:<path>#<field>`) and the `SecretStore` port in the gateway's shared
  kernel; `VaultSecretStore` with Spring Vault (`spring-vault-core`, its version managed in the parent POM because the
  Spring Boot BOM does not) and an AppRole login (`ddc.gateway.vault.uri`, `ddc.gateway.vault.app-role.role-id`,
  `ddc.gateway.vault.app-role.secret-id-file`); `LocalSecretStore` for `env:` and `file:` (ADR-137).
* A secret's value is a short-lived object used once (`use(...)`), never a `String` field, and never logged (ADR-136).
* GH-1's `application.properties` takes the configuration database's credentials from the environment; they become
  secret references here, since the production profile refuses environment variables.
* The configuration database's password becomes `ddc.gateway.configuration-database.password` as a secret reference;
  the pool draws every new physical connection from a `DataSource` that reads the reference for that connection, so a
  rotated password takes effect at the next connection, also after an authentication failure (maintainer,
  2026-12-07).
* The Vault session renews its token on the shared scheduler before it expires and logs in again when it can no longer
  renew; the AppRole login reads the secret ID file again for every login (Spring Vault's
  `LifecycleAwareSessionManager`, maintainer, 2026-12-07).
* Metrics `ddc.gateway.secret.reads` and `ddc.gateway.secret.failures`, tagged by the store kind (`env`, `file`,
  `vault`) and never by a path, and `ddc.gateway.secret.stale` for the values served from the last read while Vault
  cannot be reached; a `W-` warning names the reference's location, never a value (maintainer, 2026-12-07).
* Tests and the demo use the image `hashicorp/vault`, pinned to a version (maintainer, 2026-12-07).
* A health indicator `secrets` keeps readiness down while a referenced secret was never read.
* The production profile refuses `env:` references and secret files readable by others, with error codes and
  mitigations (ADR-48).

## Dependencies

* `adopt-the-spring-platform-and-the-general-architecture-tests`

## Demo Slice (Rewind Bank)

The demo's gateway reads its configuration database password from Vault in the Compose file of
`run-the-first-orientation-scenario-with-rewind-bank`.

## Acceptance Criteria

* A message without a mitigation cannot be built (`ErrorMessageTest`).
* A duplicate, unregistered, or misplaced code fails `ErrorCatalogTest`.
* Every message written before this issue has its code and mitigation.
* The demo's error codes `E-DEMO-1` to `E-DEMO-4` are listed with their mitigations in the demo's model.
* ADR-48 is `draft` with `Needs: impl, utest` and its tests traced.
* `VaultSecretReferenceIT` (`Slow`, `ReverseProxy`, its own Vault container): the gateway logs in with an AppRole whose
  secret ID is a file, reads a rotated field without a restart, is refused a path outside its policy, keeps the value
  read last while Vault is down, and refuses a reference it never read; `Canary` finds no secret in the output.
* The configuration database's password rotates without a restart (`PasswordRotationIT`), on a login role of the
  test's own, created by its own database administrator fixture, so the other test JVMs on the shared container keep
  their logins (ADR-35).
* The Vault token is renewed before it expires, and the gateway logs in again after it expired
  (`VaultSecretReferenceIT`).
* The secret metrics count reads, failures, and values served from the last read, without a path or a value.
* Readiness is down while a referenced secret was never read.
* The production profile refuses an `env:` reference and a secret file readable by others.
* ADR-137 is `draft` with `Needs: impl, utest, itest` and its tests traced.

## Tasks

- [x] Write the builder, the catalog test, and give every earlier message its code; promote ADR-48 to `draft`.
- [x] Write `SecretReference`, `SecretStore`, `LocalSecretStore`, `VaultSecretStore`, and their unit tests.
- [x] Read the configuration database's password through a secret reference, for every new connection.
- [x] Add the secret metrics and the warning for a value served from the last read.
- [x] Add the `secrets` health indicator and the production checks with their error codes.
- [x] Write `VaultFixture` in `ddc-test-support` (a Vault container with KV version 2, an AppRole login, and a policy per
      test), `VaultSecretReferenceIT`, and `PasswordRotationIT`; promote ADR-137 to `draft`.
- [x] Document the secret references, the Vault setup, and the AppRole policy in the user guide.
- [x] Run the product discovery review before committing a visible change.
- [x] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Trace Targets

* dsn~error-codes-with-mitigations~1
* dsn~secrets-from-vault~1

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| A message without a mitigation cannot be built | `ErrorMessageTest.aMessageWithoutAMitigationHasNoText` (`[utest -> dsn~error-codes-with-mitigations~1]`) | Verified |
| A duplicate, unregistered, or misplaced code fails `ErrorCatalogTest` | `ErrorCatalogTest.reportsADuplicateAnUnregisteredAndAMisplacedCode`, and `everyCodeIsRegisteredOnceForTheModuleThatUsesIt` green on every module | Verified |
| Every message written before this issue has its code and mitigation | `F-DDC-1`, `E-DDC-2`, `E-DDC-3`, `W-DDC-4` to `W-DDC-6` in the sources; their texts in the scoped check's log | Verified |
| The demo's error codes `E-DEMO-1` to `E-DEMO-4` are listed with their mitigations | `doc/demo/rewind-bank/model.md`, "Error codes" | Verified |
| ADR-48 is `draft` with `Needs: impl, utest` and its tests traced | trace: no defects | Verified |
| `VaultSecretReferenceIT`: AppRole with a secret ID file, a rotated field, a refused path, the value read last while Vault is down, a reference never read refused, no secret in the output | `VaultSecretReferenceIT.readsARotatedFieldWithTheAppRoleAndKeepsTheLastValueWhileVaultIsDown` (`Slow`, run locally: passed), `Canary.assertAbsent` | Verified |
| The configuration database's password rotates without a restart, on a role of the test's own | `PasswordRotationIT` (passed) | Verified |
| The Vault token is renewed, and the gateway logs in again after it expired | `VaultSecretReferenceIT.renewsTheTokenAndLogsInAgainWithARotatedSecretId` (`Slow`, run locally: passed) | Verified |
| The secret metrics count reads, failures, and values served from the last read, without a path or a value | `VaultSecretStoreTest.readsARotatedValueAndKeepsTheLastOneWhileVaultIsDown`, `reportsAReferenceNeverReadUntilItIsRead` | Verified |
| Readiness is down while a referenced secret was never read | `VaultSecretStoreTest.reportsAReferenceNeverReadUntilItIsRead` (health `secrets` DOWN, then UP); `secrets` in the readiness group | Verified |
| The production profile refuses an `env:` reference and a secret file readable by others | `VaultSecretStoreTest.productionRefusesTheEnvironmentAndAFileOthersMayRead`, `SecretStoreConfigurationTest.refusesVaultWithoutTlsInProductionAndAnIncompleteAppRole` | Verified |
| ADR-137 is `draft` with `Needs: impl, utest, itest` and its tests traced | trace: no defects | Verified |

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, this changeset and the former backlog 003, ADR-35, ADR-48, ADR-52, ADR-136,
ADR-137, ADR-158, `doc/design/testing_strategy.md`, `doc/developer_guide.md`, the gateway's `application.properties`,
`BackgroundWorkConfiguration`, `SharedTestDatabase`, `Canary`, and the reference path's secret store and its tests.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | each criterion names its test; ADR-48 and ADR-137 get `Needs` and traced tests | |
| trace-targets-exist | REQUIRED | PASS | `dsn~error-codes-with-mitigations~1` and `dsn~secrets-from-vault~1` exist | |
| dependencies-done | REQUIRED | PASS | GH-4 is completed; the error codes of the former 003 come first in this issue | |
| open-questions-resolved | REQUIRED | PASS | V1 to V5 and the error codes confirmed (maintainer, 2026-12-07) | |
| scope-stays-in-bounds | FLAG | PASS | only the configuration database's password; the protocol connector's and identity plugin's secrets come with their issues | |
| failure-paths-tested | FLAG | PASS | Vault down, a path outside the policy, a reference never read, an expired token, a refused production reference | |
| scales-without-architecture-change | FLAG | PASS | each instance reads Vault itself; the value read last is only a fallback while Vault is down (ADR-52) | |
| events-stay-the-source-of-truth | FLAG | PASS | secrets are no state of the gateway and never enter an event | |
| built-as-the-gateways-own-client | FLAG | PASS | no lifecycle or stored state is added | |
