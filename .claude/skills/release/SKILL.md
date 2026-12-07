---
name: release
description: Prepare a release (doc/changes/changes_<version>.md complete and dated, revision set, a green full build including Slow tests) and start the next development version. Run only when the user explicitly asks for a release.
---

# Release

Releases follow ADR-3 (plain Maven, version in the root `pom.xml` property `revision`). Run this only when the user
explicitly asks. Nothing is deployed to a Maven repository unless the user asks for it.

## Prepare

1. Run `scripts/project-files.py sync-changes`: every changeset of `doc/changesets/<version>/` gets its line in
   `doc/changes/changes_<version>.md` and the changelog lists the version. Check that `doc/backlog/` holds no issue
   the user wants in this release.
2. Generate the rest of the release changes file, then write only what a person must write:
   * `scripts/project-files.py dependency-updates` rewrites `## Dependency Updates` against the previous release tag
     (every module, by scope, plugins included); never edit that section by hand;
   * write the `## Summary`: what a persona can do now, from the changeset lines;
   * `scripts/project-files.py release-date <yyyy-MM-dd>` sets the heading to
     `# Domain-Driven Composer <version>, released <yyyy-MM-dd>`;
   * `scripts/project-files.py check` passes.
3. Run the full local check with Slow tests (`scripts/local-ci.sh --slow --sonar`) and Grype; fix every finding.
4. Commit on the release pull request, and say before pushing that the push starts a build. Never merge without the
   user's explicit "merge".

## Publish

After the merge, and only when the user asks: tag `v<version>` on `master` and create the GitHub release with the
changes file as its notes (`gh release create`). Never start, rerun, or cancel a workflow yourself.

## Start the next version

1. Raise `revision` in the root `pom.xml` (patch by default; ask for minor or major).
2. Run `scripts/project-files.py new-version <next>`: it creates `doc/changes/changes_<next>.md` with the heading
   `# Domain-Driven Composer <next>, released ????-??-??`, `doc/changesets/<next>/`, and the changelog entry.
3. Run `./mvnw verify` and commit.
