# Domain-Driven Composer 0.1.0, released 2026-12-07

## Summary

The first release lays the ground for OS-1, "the first event reaches every database". It contains no product feature
yet; it delivers the project's foundation:

* **A spec-driven project.** Requirements, design, ADRs, the domain model, and the Rewind Bank demo specification are
  traced with OpenFastTrace, and every planned issue of the backlog carries its demo slice and planning audit.
* **A gateway skeleton on Jetty with HTTP/2.** `ddc-gateway` starts as a Spring Boot application on embedded Jetty with
  cleartext HTTP/2 (h2c) behind Traefik, request handling on virtual threads, and a readiness drain on shutdown.
* **The checks a change needs, in minutes.** `scripts/local-ci.sh --affected` runs the tests of the touched modules,
  the architecture and layout tests, the trace, the coverage gate of the changed classes, Grype, and the local Sonar
  analysis; `Daily CI` runs the full build on `master`.
* **The plan to the JDBC driver.** The backlog leads with Keycloak login forwarded to PostgreSQL, the database-neutral
  gateway protocol, the thin `ddc-jdbc` driver, and pluggable database providers, with Apache Iceberg as the event
  history in OS-2.

## Features

* GH-1: Bootstrap the Spec-Driven Project

## Documentation

* GH-1: The requirements, design, ADRs, domain model, Rewind Bank specification, backlog, and developer and user guides.

## Dependency Updates

This is the first release, so there is no previous release to compare against. The main dependencies are:

* Java 25 (JDK 27 compatibility build)
* Spring Boot 4.1.2, with embedded Jetty 12.1 and HTTP/2
* Spring Modulith 2.1.2
* Cucumber 8.0.4
* ArchUnit 1.5.1
* jMolecules 2.0.1
