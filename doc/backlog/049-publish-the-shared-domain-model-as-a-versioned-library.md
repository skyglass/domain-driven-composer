# Publish the Shared Domain Model as a Versioned Library

**Milestone:** OS-2

## Goal

Let applications outside this repository build on the same domain model: the shared domain-model library of
`run-franchise-row-a-sixth-demo-where-one-recipe-book-feeds-many-kitchens` is published as a versioned artifact, for
example to the GitHub repository's package registry, and clients on different versions of it keep working with the
same shards (maintainer, 2026-12-12).

## Design (proposed, to be confirmed with the maintainer)

* **Publishing:** the module `franchise-row-model` is released as a Maven artifact with its own version, separate from
  the product's `revision` (ADR-3), to a registry the maintainer chooses (the GitHub repository's package registry
  first). Its release follows the `release` skill: only when the maintainer asks, and never from a workflow started by
  an agent.
* **What a version means:** the library's version is the version of the domain schema the composer compiles from it
  (`compile-the-domain-schema`). A release states whether it is compatible, needs an upcast, or needs an upgrade of the
  deployed model, as the composer classifies every change.
* **One owner, many users:** a schema shared by many applications is the hardest kind to change, because every
  application must change with it. So the library belongs to one bounded context with one owner (ADR-126); other
  contexts read it through its published views and events (ADR-128), never through its tables, and every shard
  upgrades on its own schedule.
* **Version management scenarios:**
  1. **Same version everywhere.** Every till of every franchise runs version `1.0`: the composer generates the same
     tables in every shard.
  2. **A compatible change.** Version `1.1` adds an optional field. Tills on `1.0` and `1.1` work side by side in the
     same shard; the field is added by expand and contract (`upgrade-a-deployed-domain-model`).
  3. **An incompatible change.** Version `2.0` changes an event. Its upcast lets old events be read by new tills; a till
     on `1.x` that would write what `2.0` can no longer read is refused at login with an error code and a mitigation:
     upgrade the library.
  4. **Shards on different versions.** *Harbor* has moved to `2.0`, *Uptown* is still on `1.1`. Each shard's
     schema records the library version it was generated from, and the gateway refuses a till whose version does not
     fit its shard's.
  5. **One franchise first.** *Harbor* takes `2.0` as the first shard and runs on it before the others follow; if
     it fails, *Harbor* is rewound and replayed on `1.1` (`upgrade-a-deployed-domain-model`), and no other shard
     was touched.
  6. **A version is never changed after release.** A released version is immutable; a fix is a new version.
* **Model elements** (`derive-the-domain-model-from-acceptance-criteria`, listed, not written): the library version
  recorded per shard's schema; the version a client states at login, checked against it.
* **Not in this issue:** private registries of customers, signing the artifact (both later, with the release process
  of OS-2).
* **Security:** touches `involves_new_dependencies_or_services.md` (an artifact registry, and clients depending on a
  published library) and `accountability_compliance_and_auditability.md` (which library version wrote which events).
  New threat to record and mitigate: a client on a tampered or wrong library version writes events its shard cannot
  read, mitigated by the version check at login and immutable released versions.

## Dependencies

* `run-franchise-row-a-sixth-demo-where-one-recipe-book-feeds-many-kitchens`

## Demo Slice (Rewind Bank)

None: the library belongs to Franchise Row.

## Acceptance Criteria

* The shared domain-model library is published with its own version and can be used by an application outside this
  repository.
* Clients on compatible versions of the library work side by side in the same shard.
* A client whose library version does not fit its shard's schema is refused at login with an error code and a
  mitigation.
* Each shard's schema records the library version it was generated from.
* A released version is never changed.

## Tasks

- [ ] Choose the registry with the maintainer, and configure the library's release.
- [ ] Record the library version per shard's schema, and check a client's version at login.
- [ ] Write the version management scenarios and their tests.
- [ ] Document using the library in the user guide.
