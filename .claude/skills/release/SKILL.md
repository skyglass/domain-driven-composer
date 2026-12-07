---
name: release
description: Prepare a release (doc/changes/changes_<version>.md complete and dated, revision set, a green full build including Slow tests) and start the next development version. Run only when the user explicitly asks for a release.
---

# Release

Releases follow ADR-3 (plain Maven, version in the root `pom.xml` property `revision`). Run this only when the user
explicitly asks. Nothing is deployed to a Maven repository unless the user asks for it.

## Prepare

1. Check that every changeset of `doc/changesets/<version>/` has its line in `doc/changes/changes_<version>.md`
   (`manage-issues`) and that `doc/backlog/` holds no issue the user wants in this release.
2. Complete `doc/changes/changes_<version>.md`: the `## Summary`, and the `## Dependency Updates` against the previous
   release. Set its heading to `# Domain-Driven Composer <version>, released <yyyy-MM-dd>` and add it to
   `doc/changes/changelog.md`.
3. Run the full local check with Slow tests (`scripts/local-ci.sh --slow --sonar`) and Grype; fix every finding.
4. Commit on the release pull request, and say before pushing that the push starts a build. Never merge without the
   user's explicit "merge".

## Publish

After the merge, and only when the user asks: tag `v<version>` on `master` and create the GitHub release with the
changes file as its notes (`gh release create`). Never start, rerun, or cancel a workflow yourself.

## Start the next version

1. Raise `revision` in the root `pom.xml` (patch by default; ask for minor or major).
2. Create `doc/changes/changes_<next>.md` with the heading `# Domain-Driven Composer <next>, released ????-??-??` and
   `doc/changesets/<next>/`.
3. Run `./mvnw verify` and commit.
