#!/usr/bin/env python3
"""Selects the tests of a change for `scripts/local-ci.sh --affected` (ADR-34, scoped pre-merge check).

Reads the changed files against a base revision and prints shell assignments:

* SCOPE        `docs` when only documentation changed, otherwise `code`;
* MODULES      the Maven modules whose code changed, comma-separated;
* UNIT_TESTS   the surefire test patterns: the changed bounded contexts' tests, the architecture, layout, and catalog
               tests, never an integration test (a pattern given as -Dtest replaces surefire's includes);
* IT_TESTS     the failsafe test patterns: the changed contexts' integration tests and the smoke set, or ALL;
* JAVA_CHANGED `true` when Java code, a grammar, or a POM changed;
* CHANGED_CLASSES the changed main source files, for the coverage gate of the changed classes;
* CUCUMBER_FEATURES the scenario files the changed glue and scenarios run, comma-separated, or empty for every one.

The test packages mirror the production packages (ADR-50), so a change in `io/github/skyglass/ddc/gateway/eventstore/`
selects `io.github.skyglass.ddc.gateway.eventstore.**`. A change in the gateway outside a bounded context's package
selects every gateway test, because its reach is not known. A change of a library module (the database or identity SPI,
a plugin, the model, the composer, the client) selects that module's tests and the gateway's smoke set; a change of an
SPI also selects the tests of its plugins. A Flyway migration of the configuration database selects the migration tests
and the smoke set.
"""
import glob
import re
import subprocess
import sys

GATEWAY = "ddc-gateway/"
PACKAGE = "/io/github/skyglass/ddc/gateway/"
GATEWAY_PREFIXES = (GATEWAY + "src/main/java" + PACKAGE, GATEWAY + "src/test/java" + PACKAGE,
                    GATEWAY + "src/main/antlr4" + PACKAGE)
TEST_RESOURCES = GATEWAY + "src/test/resources/"
TEST_SOURCES = GATEWAY + "src/test/java"
CONTEXTS = ("intake", "replication", "access", "operations")
ALWAYS_UNIT = ("io.github.skyglass.ddc.gateway.architecture.**", "ModularityTest", "ErrorCatalogTest", "*LayoutTest",
               "DomainClassCucumberTest")
LIBRARIES = {
    "ddc-errors": ("io.github.skyglass.ddc.errors.**",),
    "ddc-database-spi": ("io.github.skyglass.ddc.database.**",),
    "ddc-database-postgresql": ("io.github.skyglass.ddc.database.postgresql.**",),
    "ddc-identity-spi": ("io.github.skyglass.ddc.identity.**",),
    "ddc-identity-keycloak": ("io.github.skyglass.ddc.identity.keycloak.**",),
    "ddc-object-storage": ("io.github.skyglass.ddc.storage.**",),
    "ddc-model": ("io.github.skyglass.ddc.model.**",),
    "ddc-composer": ("io.github.skyglass.ddc.composer.**",),
    "ddc-client": ("io.github.skyglass.ddc.client.**",),
    "ddc-jdbc": ("io.github.skyglass.ddc.jdbc.**",),
    "ddc-test-support": ("io.github.skyglass.ddc.testsupport.**",),
    "ddc-demo": ("io.github.skyglass.ddc.demo.**",),
}
# Smoke set: the gateway starts and gets ready.
SMOKE_IT = ("GatewayApplicationIT",)  # AggregateTransactionIT joins with save-and-load-an-aggregate-with-a-generated-repository.
MIGRATION_PREFIX = GATEWAY + "src/main/resources/db/migration/"
MIGRATION_IT = ("ConfigurationDatabaseIT", "EventPublicationRegistryIT")
ERROR_CODE_INDEX = "error_code_config.yml"
DOC_SUFFIXES = (".md", ".feature", ".mmd", ".svg", ".png")
NO_INTEGRATION_TESTS = "!**/*IT"
DOMAIN = "doc/design/domain/"
BDD_PREFIX = GATEWAY + "src/test/java" + PACKAGE + "bdd/"


def use_case_features():
    """Each use case's scenario file, by its glue package: context/requirement/usecase, without hyphens (ADR-50)."""
    features = {}
    for feature in glob.glob(DOMAIN + "*/requirements/*/*/scenarios.feature"):
        context, _, requirement, use_case, _ = feature[len(DOMAIN):].split("/")
        features["/".join(part.replace("-", "") for part in (context, requirement, use_case))] = feature
    return features


def acceptance_features(paths):
    """The scenario files the changed glue runs, or None for every one: a use case's own glue selects its feature, a shared
    glue class the features of the use cases whose glue names it, also through other shared glue, and a class at the
    root of bdd every feature."""
    features = use_case_features()
    texts = {user: open(user, encoding="utf-8").read() for user in glob.glob(BDD_PREFIX + "**/*.java", recursive=True)}
    selected, shared, seen = set(), [], set()
    for path in paths:
        if path.startswith(BDD_PREFIX):
            shared.append(path)
        elif path.startswith(DOMAIN) and path.endswith("/scenarios.feature"):
            selected.add(path)
    while shared:
        path = shared.pop()
        if path in seen:
            continue
        seen.add(path)
        parts = path[len(BDD_PREFIX):].split("/")
        if len(parts) == 1:
            return None
        if len(parts) >= 4 and "/".join(parts[:3]) in features:
            selected.add(features["/".join(parts[:3])])
            continue
        name = re.compile(r"\b" + re.escape(parts[-1][:-len(".java")]) + r"\b")
        for user, text in texts.items():
            # The Spring configuration registers every fixture, which is no use of it.
            if user != path and not user.endswith("/CucumberSpringConfiguration.java") and name.search(text):
                shared.append(user)
    return sorted(selected)


def changed_files(base):
    committed = subprocess.check_output(["git", "diff", "--name-only", base + "...HEAD"], text=True).split()
    uncommitted = subprocess.check_output(["git", "diff", "--name-only", "HEAD"], text=True).split()
    untracked = subprocess.check_output(["git", "ls-files", "--others", "--exclude-standard"], text=True).split()
    return sorted(set(committed + uncommitted + untracked))


def resource_users(path):
    """The test sources that name a test resource by its file name."""
    name = path.rsplit("/", 1)[1]
    found = subprocess.run(["grep", "-rlF", name, TEST_SOURCES], capture_output=True, text=True).stdout.split()
    return sorted(found)


def context_of(path):
    return path.split(PACKAGE, 1)[1].split("/", 1)[0]


def select(files):
    is_doc = lambda path: path.endswith(DOC_SUFFIXES) or path.startswith(("doc/", ".claude/", ".agents/"))
    code = [path for path in files if not is_doc(path)]
    if not code:
        return {"SCOPE": "docs", "MODULES": "", "UNIT_TESTS": ",".join(ALWAYS_UNIT + (NO_INTEGRATION_TESTS,)),
                "IT_TESTS": "", "JAVA_CHANGED": "false", "CHANGED_CLASSES": "", "CUCUMBER_FEATURES": ""}
    modules, contexts, tests = set(), set(), set()
    everything = acceptance = False
    for path in code:
        module = path.split("/", 1)[0]
        if module in LIBRARIES:
            modules.add(module)
        elif path == ERROR_CODE_INDEX:
            pass  # checked by ErrorCatalogTest, which always runs
        elif path.startswith(TEST_RESOURCES):
            users = resource_users(path)
            everything = everything or not users
            for user in users:
                first = context_of(user) if PACKAGE in user else ""
                if first in CONTEXTS:
                    contexts.add(first)
                else:
                    tests.add(user.rsplit("/", 1)[1][:-len(".java")])
        elif path.startswith(MIGRATION_PREFIX):
            modules.add("ddc-gateway")
            tests.update(MIGRATION_IT)
        elif path.startswith(GATEWAY_PREFIXES):
            modules.add("ddc-gateway")
            first = context_of(path)
            if first in CONTEXTS:
                contexts.add(first)
            elif first == "bdd":
                acceptance = True
            elif first == "architecture":
                pass
            elif path.startswith(GATEWAY_PREFIXES[1]) and path.endswith(".java"):
                tests.add(path.rsplit("/", 1)[1][:-len(".java")])
            else:
                everything = True
        elif path.startswith(GATEWAY) or path in ("pom.xml",) or path.startswith(("parent/", "scripts/", ".github/")):
            everything = True
    features = ""
    if everything:
        unit, integration = ["io.github.skyglass.ddc.**"], ["ALL"]
    else:
        prefix = "io.github.skyglass.ddc.gateway."
        unit = [prefix + context + ".**" for context in sorted(contexts)] + list(ALWAYS_UNIT)
        integration = [prefix + context + ".**.*IT" for context in sorted(contexts)] + list(SMOKE_IT)
        unit += sorted(name for name in tests if not name.endswith("IT"))
        integration += sorted(name for name in tests if name.endswith("IT"))
        if acceptance:
            # Only the features of the changed glue and scenarios run, every feature when glue at the root of bdd changed.
            integration.append("GatewayCucumberIT")
            selected = acceptance_features(files)
            features = "" if selected is None else ",".join(selected)
        for module in sorted(modules & set(LIBRARIES)):
            unit += LIBRARIES[module]
            integration += [pattern + ".*IT" for pattern in LIBRARIES[module]]
    java = any(path.endswith((".java", "pom.xml", ".g4")) for path in code)
    classes = [path.split("src/main/java/", 1)[1] for path in code
               if "/src/main/java/" in path and path.endswith(".java")]
    unit, integration = list(dict.fromkeys(unit + [NO_INTEGRATION_TESTS])), list(dict.fromkeys(integration))
    return {"SCOPE": "code", "MODULES": ",".join(sorted(modules)), "UNIT_TESTS": ",".join(unit),
            "IT_TESTS": ",".join(integration), "JAVA_CHANGED": "true" if java else "false",
            "CHANGED_CLASSES": ",".join(classes), "CUCUMBER_FEATURES": features}


def main():
    base = sys.argv[1] if len(sys.argv) > 1 else "origin/main"
    for key, value in select(changed_files(base)).items():
        print(f"{key}='{value}'")


if __name__ == "__main__":
    main()
