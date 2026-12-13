---
name: enforce-architecture-rules
description: Turn a code-checkable rule of an architecture decision (ADR) into an ArchUnit test traced with OpenFastTrace, so the build and the CI job build-and-test fail when the code breaks the decision, and check that the unit tests marked for an ADR really assert its other rules. Use when writing or changing an ADR, when a review finds a recurring structural mistake, when the user asks to enforce a rule on the code level, and when the user asks whether the utest markers of a branch mean something.
argument-hint: "<ADR number or dsn id> | review | markers [--verify]"
---

# Enforce architecture decisions with ArchUnit

ADR-17 requires that every rule of an architecture decision that can be
checked on the compiled classes is enforced by an ArchUnit test. ArchUnit is
already on the test classpath (`com.tngtech.archunit:archunit`, version
managed in `parent/pom.xml` and also used by Spring Modulith; 1.5 or later
reads Java 27 class files for the CI job `next-java-compatibility`).

## When a rule is code-checkable

Good candidates: annotations that classes of a kind must (not) have, naming
conventions, which packages or layers may depend on which, forbidden APIs
(for example `java.util.Date`, field injection, `System.out`), and where
classes of a kind must live. Rules about runtime behavior, data, or
configuration belong in unit or integration tests instead. Module boundaries
between Spring Modulith application modules are already checked by
`ModularityTest` (ADR-4); do not duplicate them.

`JMoleculesArchitectureTest` (ADR-42) runs the rules of `jmolecules-archunit` on the jMolecules markers: aggregates
and entities declare an `@Identity`, entities stay in their aggregate, value objects refer to no aggregate or entity,
aggregates are referred to by identity (except ADR-20's published snapshots), every adapter is `@PrimaryAdapter` or
`@SecondaryAdapter`, and the hexagonal directions hold (`ensureHexagonal`). Before writing a DDD or hexagonal rule of
your own, check whether `JMoleculesDddRules` or `JMoleculesArchitectureRules` already has it, and match markers with
`areMetaAnnotatedWith`, so that the project's DDD-named markers (`@ApplicationService`, `@DomainService`,
`@ChannelAdapter`, meta-annotated with their jMolecules term) count too. `ModularityTest` verifies the module
boundaries without the jMolecules rules, which run only in that test.
`HexagonalArchitectureTest` (ADR-20) checks the layers and building blocks,
`ApiModelArchitectureTest` (ADR-22) keeps the API model at the application boundary,
`ThinRestControllerArchitectureTest` (ADR-21) keeps controllers to delegation, and
`DomainModelArchitectureTest` holds the rules of ADR-19 (domain services, repositories, no
infrastructure in domain code); `DomainModelSynchronizationArchitectureTest` compares the
domain documents with the Java types (ADR-18, `sync-domain-model` skill). Prefer a fixture
nested in the test over new fixture files, and pass the package pattern to the rule so the
fixture can match it.

## Evidence of an ADR

ADR-166 decides what an ADR needs; this is the review that places its tags:

* A draft or approved ADR needs at least one test type, `utest` or `itest`, at the test that fails when the decision
  breaks.
* `impl` only where production code carries the decision, next to the narrowest method that does; never as a
  placeholder to make the trace look complete. A rule ArchUnit enforces across all code has no single method, so its
  ADR needs only `utest`, traced at the ArchUnit test.
* An ADR proven by scenarios or a build check also names the test that enforces it (ADR-7's
  `CucumberSuitesArchitectureTest`), and keeps `scn` beside it.
* A proposed ADR has no evidence needs yet, but already has its `Covers`, and lists `dsn` or `thrt` in its `Needs` as
  soon as a narrower decision or a threat covers it.
* No test can tell a real carrier from a placeholder: in every review, check that each `[impl -> dsn~...]` sits on
  production code that carries the decision.

## Steps

1. **Record the rule in the ADR** (`doc/design/architecture_decisions.md`):
   state it precisely, and add `Needs: utest` to the decision's `dsn`
   item (plus `impl` only when production code carries the decision with
   its own tags, never as a placeholder: a rule ArchUnit enforces across all
   code has no such method; with `Status: draft` once implemented). The decision covers what it serves (a
   requirement, a constraint, a threat, or a broader ADR it refines), and the
   covered item lists `dsn` in its `Needs` (ADR-166). An ADR that a narrower
   decision or a threat covers lists `dsn` or `thrt` in its `Needs`, also
   while proposed. A constraint never carries `utest` or `itest` itself: its
   decision does.
2. **Write the test** in the module whose code it checks, in
   `src/test/java/<module package>/architecture/<Topic>ArchitectureTest.java`.
   Import only the module's production classes, and give the rule a
   `because(...)` text that names the decision:

   ```java
   class TransactionArchitectureTest {
       private static final JavaClasses CLASSES = new ClassFileImporter()
               .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
               .importPackages("io.github.skyglass.ddc.gateway");

       // [utest -> dsn~transactional-application-services~1]
       @Test
       void servicesAreTransactional() {
           classes().that().areAnnotatedWith(Service.class)
                   .should().beAnnotatedWith(Transactional.class)
                   .because("ADR-xx: application services are the transaction boundary")
                   .check(CLASSES);
       }
   }
   ```

   This is the reference example only: it would belong to a decision "all
   `@Service` classes are `@Transactional`". Write such a rule only when an
   ADR makes that decision.
3. **Prove the rule fails**: write a deliberate violation as a test fixture
   in a package outside `io.github.skyglass.ddc.gateway` (as
   `io.github.skyglass.ddc.modularityfixture` does for `ModularityTest`), import it with
   `ImportOption.Predefined.ONLY_INCLUDE_TESTS`, and assert that
   `rule.check(...)` throws `AssertionError`.
4. **Fix existing violations** before merging, or record approved exceptions
   in the ADR and exclude them explicitly in the rule
   (`.and().doNotHaveFullyQualifiedName(...)`), never by weakening the rule
   silently.
5. **Run** `./mvnw verify`. The test runs with the unit tests, in CI in the job
   `build-and-test`, and
   OpenFastTrace fails if the decision's `utest` evidence is missing.

## review

List the ADRs with `Status: draft` or `proposed`, find rules in them that
are code-checkable but have no `[utest -> ...]` tag in an `*ArchitectureTest`,
and propose tests for them. Ask the user before adding rules that existing
code violates.

## markers

OpenFastTrace only checks that an ADR with `Needs: utest` has at least one `[utest -> dsn~...]` marker. This mode
runs the check of ADR-38 (`dsn~unit-test-markers-assert-their-rules~1`) for the rules ArchUnit cannot check: behavior,
data, and configuration.

**Boundary:** a business rule of a domain class is not an ADR rule. It is a dom item with its scenarios, proven on domain
objects (ADR-41, `specify-domain-classes`); a rule a client sees is a requirement with scenarios. Neither ever gets a
`[utest -> ...]` marker: a requirement `Needs: scn` only, and a dom item `Needs: scn` only. This check covers `dsn~` and
`constr~` items alone.

**Gate:** a new marker scheme or a new kind of evidence is structure: check ADR-39 before introducing one.

**Scope:** the items the current branch adds or changes (`git diff origin/main --
doc/design/architecture_decisions.md doc/design/constraints.md`) whose `Needs` include `utest` (and `itest`, checked
the same way with `*IT` tests). A finding on another item is named as a follow-up and not changed.

1. **Split each item into rules.** One rule per promise of its decision text, condition and outcome, numbered per item
   (R1, R2, ...). Record the split in the issue's changeset, next to `## Acceptance Evidence`, so later runs and
   reviews use the same split; ask the user when a decision is unclear to split, and never edit the ADR for it.
2. **Find each rule's implementation** under the item's `[impl -> ...]` markers. A rule without one is an `impl`
   finding.
3. **Collect candidate tests:** the unit tests that call those methods directly, or through the use case with its ports
   doubled. Acceptance tests (`*AcceptanceTest`) are context only and never count.
4. **Read each test's body, not its name.** A test checks a rule when it sets up the rule's condition, asserts its
   outcome, and would fail if the outcome changed. Running the code without asserting the outcome does not count.
5. **Sort each test and item pair:**
   * `covered`: the test checks a rule of the item and carries its marker;
   * `missing-marker`: the test checks a rule of the item without the marker;
   * `wrong-marker`: the test carries the marker but checks no rule of the item;
   * `uncovered-rule`: no test checks the rule.
6. **Mutation check, only on request (`--verify`):** for each rule, break its implementation in a copy (flip the
   condition, drop the outcome), run the marked tests, confirm that one fails, and restore the code. Never leave the
   working tree changed.
7. **Report** per item and rule, with the class, the test (`Class#method`, and its layer: domain, application, or
   adapter), the suggested marker changes, the unmarked tests of technical details that need no marker, and the
   follow-ups outside the branch. Wait for the user's confirmation, then apply only marker additions and removals.

**Marker rules:**

* One test may carry markers of several items when it checks a rule of each.
* A technical detail no item states gets no marker: accessors, default values, serialization shapes, cancellation.
* The marker goes on the line above the test method, one per line (implement-issue, step 6).
* Prefer the lowest layer that owns the rule (ADR-19): a domain rule needs a domain test; a use-case test with doubled
  ports may carry the marker too, but does not replace it.

**Findings:** every class except `covered` is fixed before the merge (`merge-current-pr`, step 2); none is left as a
warning. Writing a test for an `uncovered-rule` is offered, and done only when the user agrees.

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.
