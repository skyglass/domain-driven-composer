---
name: maintain-multi-module-project
description: Maintain the Maven multi-module build and the Spring Modulith application modules - add or remove a module, extract duplicated code into a cohesive module, review module dependencies for coupling, and keep the parent POM, ADRs, and docs in sync. Use when adding a module, moving code between modules, finding duplicated code, changing module dependencies, or reviewing module structure.
argument-hint: "add <module> | extract <code> | review"
---

# Maintain the multi-module project

The rules are ADR-2 "Cohesive modules with low coupling and no duplication"
and ADR-1 (deployables) in `doc/design/architecture_decisions.md`. They
apply to Maven modules (`ddc-gateway`, the database and identity plugins
behind `ddc-database-spi` and `ddc-identity-spi`, and extracted libraries)
and to the Spring Modulith application modules inside `ddc-gateway`
(`intake`, `access`, `operations`, `replication`).

For a larger multi-module example, see the module table of
`doc/design/building_block_view.md` and Rewind Bank in `ddc-demo`: an
application that depends only on `ddc-client` and, at build time, on
`ddc-composer`, with its test fixtures from `ddc-test-support`.

## Rules

1. **One purpose per module.** A module owns one capability or one
   technical concern, and its name says which. Never create a "common",
   "shared", or "utils" module that collects unrelated code.
2. **No duplication.** If the same logic exists, or is about to exist, in
   two or more modules, do not copy it. Extract it:
   * into a new Maven module, if it is a cohesive library used by several
     deployables (for example a record format or a client API);
   * into its own Spring Modulith application module, or the owning
     module's API package, if it is domain logic inside `ddc-gateway`.

   Extract only when the result is cohesive. If the duplicated pieces have
   different reasons to change, they are not the same thing: keep them
   apart and document why.
3. **Low coupling.**
   * Dependencies are acyclic and point from deployables to libraries.
     The parent POM bans cycles (`banCircularDependencies`).
   * A module uses only another module's published API: the top-level
     package or a named interface of an application module, and the public
     API of a library. Never use internals, reflection on another module's
     classes, or another module's `test-jar`.
   * Prefer events over synchronous calls between application modules
     (ADR-5), and synchronous calls only where the caller needs the
     answer.
   * Shared test fixtures go into a dedicated test-support module, used
     with `test` scope.
4. **The build checks the rules.** `./mvnw verify` fails on duplicated code
   (PMD `aggregate-cpd-check` across all modules, 100 tokens), on used but
   undeclared or unused declared dependencies
   (`maven-dependency-plugin:analyze-only`; class-free Spring Boot starters
   excepted), and on dependency cycles (`banCircularDependencies`). Fix the
   cause; do not raise thresholds or add ignores without recording why in
   ADR-2.
5. **The parents manage versions.** Library versions come from
   `parent/pom.xml` (Spring Boot BOM, `dependencyManagement`), and so do
   all plugin versions (`pluginManagement`). Modules declare dependencies
   and plugins without versions. The structure follows ADR-3.

## add `<module>`

1. Check that the module has one purpose and does not duplicate an
   existing one (rule 1).
2. Create `<module>/pom.xml` with version `${revision}` and `parent/pom.xml`
   as its parent, add it to the root `pom.xml` `<modules>` and (if used by
   other modules) to the `dependencyManagement` of `parent/pom.xml`, and give
   it its error-code prefix in `error_code_config.yml` (ADR-48).
3. Use the package `io.github.skyglass.ddc.<area>` (`io.github.skyglass.ddc.gateway.<area>` inside the gateway); keep the module's API
   in its top-level package.
4. Add the module to the Building Block View and, if it is a deployable,
   to ADR-1, the Deployment View, CI, and `scripts/sonar-local.sh` (if
   paths change).
5. Run `./mvnw verify`.

## extract `<code>`

1. Find all copies (search for the class names, method bodies, and
   constants).
2. Decide the target (rule 2): new Maven module, application module, or
   API package. Write down why it is cohesive.
3. Move the code once, make every user depend on the target's API, delete
   the copies, and move their tests with the code. Keep trace tags next to
   the moved code.
4. Update the Building Block View, and ADR-2 if the extraction sets a new
   precedent.
5. Run `./mvnw verify`.

## review

1. Run `./mvnw verify` and fix every CPD and dependency-analysis failure.
   Then read `./mvnw -q dependency:tree` per module: look for dependencies
   from libraries to deployables and for modules that depend on more than
   they need.
2. Search for duplicated logic across modules (same class names,
   copied methods, repeated SQL or constants).
3. Once `enforce-spring-modulith-module-boundaries` is implemented, run the
   `ModularityTest` (`ApplicationModules.verify()`), and read the generated
   module documentation in `doc/design/modules/`.
4. Report each finding with the rule it violates and the proposed fix
   (extract, move, or invert the dependency). Fix only what the user
   approves; larger changes become backlog issues (`create-backlog-issue`).
