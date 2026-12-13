---
name: release
description: Prepare a release (doc/changes/changes_<version>.md complete, dated, and with a code name, preconditions checked, a green full build including Slow tests) on a prepare-release-<version> pull request, publish it with the Release workflow after the merge, and start the next development version. Run only when the user explicitly asks for a release.
argument-hint: "prepare [<version>] | publish <version> | next <version>"
---

# Release

Releases follow ADR-3 (plain Maven, version in the `parent/pom.xml` property `revision`). Versions follow SemVer; the
Git tag is `v<version>`. Run this only when the user explicitly asks for a release step. Nothing is deployed to a Maven
repository unless the user asks for it.

## How a release happens

* The release notes are `doc/changes/changes_<version>.md`. The file exists during the whole development of a version,
  with the header `# Domain-Driven Composer <version>, released ????-??-??`; `scripts/project-files.py
  dependency-updates` writes its `## Dependency Updates`, and `doc/changes/changelog.md` lists every version.
* The `Release` workflow (`.github/workflows/release.yml`) runs only when started by hand, on `main`. It refuses a
  changes file without a release date, builds the project, and creates the GitHub release `v<version>` with the
  changes file as notes and the gateway jar and its checksum attached.
* GitHub Actions starts no build on a pull request, a push, or a merge (ADR-34). The release workflow is started only
  with the user's explicit permission for that release, never on your own.

## prepare `[<version>]`

1. **Check the preconditions,** and stop with a list of problems if one fails:
   * on an up-to-date `main`, clean working tree, and the latest `Daily CI result` green or its failures understood;
   * `<version>` equals `revision` in `parent/pom.xml` (default: use it), and no GitHub release `v<version>` exists;
   * every changeset in `doc/changesets/<version>/` has all tasks ticked and its acceptance evidence complete, or the
     user agreed to defer it (`manage-issues` "defer");
   * every completed changeset has exactly one `* GH-<N>: ...` line in `doc/changes/changes_<version>.md`, and every
     line there has a changeset;
   * no `Status: proposed` trace item is named in a completed changeset's Trace Targets, or the user agreed that a
     later issue owns its evidence.
2. **Branch:** `git switch -c prepare-release-<version>` from `main`.
3. **Finish the changes file:**
   * set the header date to the planned merge date (`YYYY-MM-DD`, ask when it is not today);
   * add `Code name: <a short phrase>` below the header;
   * check that the `## Summary` names, in plain words, what each completed changeset lets a person do, and no more than
     its acceptance evidence proved, measured gaps included;
   * remove empty sections and placeholder lines;
   * regenerate `## Dependency Updates` with `scripts/project-files.py dependency-updates`, and check that
     `doc/changes/changelog.md` lists the version.
4. **Verify:** the full local check with Slow tests and Sonar, `scripts/local-ci.sh --slow --sonar`, and fix every
   finding (`create-pr-for-backlog-issue`, "Check the PR build").
5. **Commit and open a pull request** titled `Prepare release <version>`, and say before pushing that the push starts
   no build. Never merge it without the user's explicit "merge".
6. **Report** the pull request, the checks run, and that publishing follows the merge.

## publish `<version>`

After the prepare pull request is merged, and only with the user's permission to start the workflow for this release:

1. `git switch main && git pull --ff-only`, and check that the changes file on `main` has the release date.
2. `gh workflow run release.yml --ref main`, then watch it to its end (`gh run watch`).
3. Check the release: `gh release view v<version>` shows the notes and the attached jar and checksum.
4. **Manual fallback,** when the workflow cannot run (a provider block): tag `v<version>` on `main` and
   `gh release create v<version> --target main --title "Domain-Driven Composer <version>" --notes-file
   doc/changes/changes_<version>.md`, and say that no artifact is attached.

## next `<version>`

After the GitHub release exists:

1. Branch from `main` (`start-development-<version>`), and set `revision` in `parent/pom.xml` to `<version>` (patch by
   default; ask for minor or major).
2. Create `doc/changes/changes_<version>.md` with the header `# Domain-Driven Composer <version>, released ????-??-??`
   and an empty `## Summary`, add it at the top of `doc/changes/changelog.md`, and create `doc/changesets/<version>/`.
3. Run `scripts/project-files.py generate-poms` and `./mvnw verify`, commit, and open a pull request
   `Start development of <version>`.

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.
