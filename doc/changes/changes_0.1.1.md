# Domain-Driven Composer 0.1.1, released 2026-12-13

Code name: Your Own Login Through the Gateway

## Summary

* The gateway publishes its OpenAPI document at `/v3/api-docs` with Swagger UI, and its modules exchange events that
  are retried, kept as failed publications instead of lost, and have their effect once.
* Every change is checked by the general architecture tests, and a daily CI build runs on `main`.
* Operators see every background job of an instance at `/actuator/jobs`; liveness restarts an instance whose
  scheduler stopped, and old module event records are purged after a retention of 7 days.
* Every message has a stable code and a mitigation; the gateway reads its configuration database's password through a
  secret reference, from Vault or a mounted file, for every new connection, so a rotated password needs no restart.
* Developers annotate their aggregates and events, and every build writes the domain schema into their jar, refusing a
  field it cannot store with an error code that names the field.
* Every build also generates each aggregate's event, stream, state, idempotency, and outbox tables as a migration in
  the dialect of the chosen database plugin, PostgreSQL first, so developers write no DDL.
* A DBA or a schema's owner declares, lists, and ends a schema's configuration with plain SQL through the gateway
  (`CREATE GATEWAY SCHEMA`, `SHOW GATEWAY SCHEMAS`, `DROP GATEWAY SCHEMA`) from any PostgreSQL client, and each
  refusal says why and what to do next.
* A database plugin is a jar on the gateway's class path: the gateway finds every installed provider at start, shows
  them in readiness, and refuses to start with a clear error when one is missing, fails, or is installed twice; the
  user guide shows how to write one and check it with the compatibility kit.
* A PostgreSQL client works through the gateway as with PostgreSQL: the gateway serves the wire protocol, opens each
  session with the client's own login, password or OpenID token, and passes every statement through unchanged;
  PostgreSQL authenticates the login and its role's grants decide, while Keycloak only issues tokens. In production the
  protocol runs through Traefik with TLS passed through, a bounded number of sessions, and a readiness drain.
* A client talks to the gateway in its own database-neutral protocol on WebSocket (`/ws/v1`), logging in with its own
  Keycloak token or database password, and runs SQL, batches, transactions, and large results in chunks as its own
  role; the protocol is documented message by message, and a fast client is slowed down instead of cut off.
* Java applications and JDBC tools use `ddc-jdbc`, the gateway's own JDBC driver: it logs in with Keycloak through
  Traefik, renews its token, reconnects after a dropped connection or to another host when one drains, and works in
  DBeaver and CloudBeaver with a connection template.
* What the gateway costs is measured against PostgreSQL's own driver on Rewind Bank data, and the defects found were
  fixed: large results and batches reach 70% to 93% of the direct baseline on most paths; three paths stay below 70%
  with their measured cause, handed to OS-2 (`doc/experiments/ddc-jdbc-benchmark.md`).
* Files are kept in S3-compatible object storage behind one port, on SeaweedFS locally and S3 on AWS, with conditional
  creates so that two writers never overwrite each other.
* The gateway's instances form one instance group: three instances elect one leader over mutual TLS, elect another
  within three election timeouts when it stops, and show the leader, term, and peers in readiness and metrics; a
  single instance runs alone in development.

## Features

* GH-4: Adopt the Spring Platform and the General Architecture Tests
* GH-6: Register Background Jobs and Purge Old Records
* GH-8: Read Every Secret Through Secret References from Vault
* GH-19: Describe Aggregates with Annotations and Compile a Domain Schema
* GH-21: Generate the Event, State, and Outbox Tables in the Dialect of a Plugin
* GH-25: Declare Each Schema's Configuration and Route Statements by It
* GH-27: Pass PostgreSQL Statements Through with the Client's Own Login
* GH-29: Declare Gateway Schemas with SQL
* GH-31: Log In with an OpenID Token Through the PostgreSQL Protocol
* GH-33: Serve the PostgreSQL Protocol Through Traefik and Drain It
* GH-35: Define a Pluggable Database Provider SPI
* GH-37: Serve the Gateway's Database-Neutral Protocol over WebSocket
* GH-39: Connect with the JDBC Driver
* GH-41: Benchmark ddc-jdbc Against PostgreSQL's Driver with Rewind Bank Data
* GH-43: Log In with ddc-jdbc Through Traefik and Keycloak, and Reconnect
* GH-45: Use DBeaver and CloudBeaver with ddc-jdbc
* GH-47: Bring Large Results and Batches Through the Gateway Close to the Direct Baseline
* GH-49: Keep Objects in S3-Compatible Storage Behind One Port
* GH-51: Run One Raft Group over the Gateway's Instances

## Refactorings

* GH-11: Share One PostgreSQL Container Across Test JVMs
* GH-13: Share a Real Keycloak and Vault in the Test Environment
* GH-15: Probe Which Protocol PostgreSQL Drivers Speak
* GH-17: Probe PostgreSQL's OpenID Login

## Dependency Updates

### Database SPI

#### Compile Dependency Updates

* Updated `io.github.skyglass.ddc:ddc-errors:0.1.0` to `0.1.1`
* Added `io.github.skyglass.ddc:ddc-identity-spi:0.1.1`

#### Test Dependency Updates

* Added `com.h2database:h2:2.4.240`

### PostgreSQL database plugin

#### Compile Dependency Updates

* Updated `io.github.skyglass.ddc:ddc-database-spi:0.1.0` to `0.1.1`
* Added `io.github.skyglass.ddc:ddc-errors:0.1.1`
* Added `io.github.skyglass.ddc:ddc-identity-spi:0.1.1`
* Added `org.antlr:antlr4-runtime:4.13.2`

#### Test Dependency Updates

* Added `ch.qos.logback:logback-classic:1.5.38`
* Added `io.github.skyglass.ddc:ddc-test-support:0.1.1`
* Added `org.testcontainers:testcontainers-postgresql:2.0.5`

### Identity SPI

#### Compile Dependency Updates

* Updated `io.github.skyglass.ddc:ddc-errors:0.1.0` to `0.1.1`

### Keycloak identity plugin

#### Compile Dependency Updates

* Added `com.nimbusds:nimbus-jose-jwt:10.11`
* Added `io.github.skyglass.ddc:ddc-errors:0.1.1`
* Updated `io.github.skyglass.ddc:ddc-identity-spi:0.1.0` to `0.1.1`

### Object Storage

#### Compile Dependency Updates

* Added `io.github.skyglass.ddc:ddc-errors:0.1.1`
* Added `software.amazon.awssdk:auth:2.60.4`
* Added `software.amazon.awssdk:aws-core:2.60.4`
* Added `software.amazon.awssdk:http-client-spi:2.60.4`
* Added `software.amazon.awssdk:profiles:2.60.4`
* Added `software.amazon.awssdk:regions:2.60.4`
* Added `software.amazon.awssdk:s3:2.60.4`
* Added `software.amazon.awssdk:sdk-core:2.60.4`
* Added `software.amazon.awssdk:url-connection-client:2.60.4`

#### Test Dependency Updates

* Added `ch.qos.logback:logback-classic:1.5.38`
* Added `io.github.skyglass.ddc:ddc-test-support:0.1.1`
* Added `org.assertj:assertj-core:3.27.7`
* Added `org.junit.jupiter:junit-jupiter:6.0.3`
* Added `org.postgresql:postgresql:42.7.14`
* Added `org.testcontainers:testcontainers-postgresql:2.0.5`
* Added `org.testcontainers:testcontainers:2.0.5`

#### Plugin Dependency Updates

* Added `org.antlr:antlr4-maven-plugin:4.13.2`
* Added `org.apache.maven.plugins:maven-clean-plugin:3.5.0`
* Added `org.apache.maven.plugins:maven-compiler-plugin:3.14.1`
* Added `org.apache.maven.plugins:maven-dependency-plugin:3.11.0`
* Added `org.apache.maven.plugins:maven-deploy-plugin:3.1.4`
* Added `org.apache.maven.plugins:maven-enforcer-plugin:3.6.2`
* Added `org.apache.maven.plugins:maven-failsafe-plugin:3.6.1`
* Added `org.apache.maven.plugins:maven-install-plugin:3.1.4`
* Added `org.apache.maven.plugins:maven-jar-plugin:3.4.2`
* Added `org.apache.maven.plugins:maven-pmd-plugin:3.28.0`
* Added `org.apache.maven.plugins:maven-resources-plugin:3.3.1`
* Added `org.apache.maven.plugins:maven-site-plugin:3.21.0`
* Added `org.apache.maven.plugins:maven-surefire-plugin:3.6.1`
* Added `org.apache.maven.plugins:maven-toolchains-plugin:3.2.0`
* Added `org.codehaus.mojo:flatten-maven-plugin:1.7.3`
* Added `org.itsallcode:openfasttrace-maven-plugin:3.1.0`
* Added `org.jacoco:jacoco-maven-plugin:0.8.15`
* Added `org.springframework.boot:spring-boot-maven-plugin:4.1.2`

### API model

#### Compile Dependency Updates

* Added `org.jmolecules:jmolecules-ddd:2.0.1`
* Added `org.jmolecules:jmolecules-events:2.0.1`

### Domain composer

#### Compile Dependency Updates

* Updated `io.github.skyglass.ddc:ddc-database-spi:0.1.0` to `0.1.1`
* Added `io.github.skyglass.ddc:ddc-errors:0.1.1`
* Updated `io.github.skyglass.ddc:ddc-model:0.1.0` to `0.1.1`
* Added `org.jmolecules:jmolecules-ddd:2.0.1`
* Added `org.jmolecules:jmolecules-hexagonal-architecture:2.0.1`
* Added `tools.jackson.core:jackson-databind:3.1.7`

#### Test Dependency Updates

* Added `io.cucumber:cucumber-java:8.0.4`
* Added `io.cucumber:cucumber-junit-platform-engine:8.0.4`
* Updated `io.github.skyglass.ddc:ddc-database-postgresql:0.1.0` to `0.1.1`
* Added `org.junit.platform:junit-platform-suite-api:6.0.3`
* Added `org.junit.platform:junit-platform-suite:6.0.3`

### Java client

#### Compile Dependency Updates

* Updated `io.github.skyglass.ddc:ddc-model:0.1.0` to `0.1.1`

### JDBC driver

#### Compile Dependency Updates

* Removed `io.github.skyglass.ddc:ddc-database-spi:0.1.0`
* Added `io.github.skyglass.ddc:ddc-errors:0.1.1`
* Added `tools.jackson.core:jackson-core:3.1.7`
* Added `tools.jackson.core:jackson-databind:3.1.7`

#### Test Dependency Updates

* Added `ch.qos.logback:logback-classic:1.5.38`
* Added `org.awaitility:awaitility:4.3.0`
* Added `org.eclipse.jetty.websocket:jetty-websocket-jetty-api:12.1.14`
* Added `org.eclipse.jetty.websocket:jetty-websocket-jetty-server:12.1.14`
* Added `org.eclipse.jetty:jetty-server:12.1.14`
* Added `org.eclipse.jetty:jetty-util:12.1.14`

#### Plugin Dependency Updates

* Added `org.apache.maven.plugins:maven-shade-plugin:3.6.0`

### CloudBeaver plugin

#### Plugin Dependency Updates

* Added `org.antlr:antlr4-maven-plugin:4.13.2`
* Added `org.apache.maven.plugins:maven-clean-plugin:3.5.0`
* Added `org.apache.maven.plugins:maven-compiler-plugin:3.14.1`
* Added `org.apache.maven.plugins:maven-dependency-plugin:3.11.0`
* Added `org.apache.maven.plugins:maven-deploy-plugin:3.1.4`
* Added `org.apache.maven.plugins:maven-enforcer-plugin:3.6.2`
* Added `org.apache.maven.plugins:maven-failsafe-plugin:3.6.1`
* Added `org.apache.maven.plugins:maven-install-plugin:3.1.4`
* Added `org.apache.maven.plugins:maven-jar-plugin:3.4.2`
* Added `org.apache.maven.plugins:maven-pmd-plugin:3.28.0`
* Added `org.apache.maven.plugins:maven-resources-plugin:3.3.1`
* Added `org.apache.maven.plugins:maven-site-plugin:3.21.0`
* Added `org.apache.maven.plugins:maven-surefire-plugin:3.6.1`
* Added `org.apache.maven.plugins:maven-toolchains-plugin:3.2.0`
* Added `org.codehaus.mojo:flatten-maven-plugin:1.7.3`
* Added `org.itsallcode:openfasttrace-maven-plugin:3.1.0`
* Added `org.jacoco:jacoco-maven-plugin:0.8.15`
* Added `org.springframework.boot:spring-boot-maven-plugin:4.1.2`

### Test support

#### Compile Dependency Updates

* Added `ch.qos.logback:logback-classic:1.5.38`
* Added `ch.qos.logback:logback-core:1.5.38`
* Added `com.github.docker-java:docker-java-api:3.7.1`
* Added `io.github.skyglass.ddc:ddc-database-spi:0.1.1`
* Added `io.github.skyglass.ddc:ddc-identity-spi:0.1.1`
* Added `org.assertj:assertj-core:3.27.7`
* Added `org.bouncycastle:bcpkix-jdk18on:1.85`
* Added `org.bouncycastle:bcprov-jdk18on:1.85`
* Added `org.junit.jupiter:junit-jupiter-api:6.0.3`
* Added `org.slf4j:slf4j-api:2.0.20`
* Added `org.springframework.vault:spring-vault-core:4.1.2`
* Added `org.testcontainers:testcontainers-vault:2.0.5`
* Added `software.amazon.awssdk:auth:2.60.4`
* Added `software.amazon.awssdk:aws-core:2.60.4`
* Added `software.amazon.awssdk:http-client-spi:2.60.4`
* Added `software.amazon.awssdk:profiles:2.60.4`
* Added `software.amazon.awssdk:regions:2.60.4`
* Added `software.amazon.awssdk:s3:2.60.4`
* Added `software.amazon.awssdk:sdk-core:2.60.4`
* Added `software.amazon.awssdk:url-connection-client:2.60.4`

#### Runtime Dependency Updates

* Added `org.postgresql:postgresql:42.7.14`

#### Test Dependency Updates

* Removed `org.assertj:assertj-core:3.27.7`
* Removed `org.junit.jupiter:junit-jupiter:6.0.3`

### Gateway

#### Compile Dependency Updates

* Added `com.zaxxer:HikariCP:7.0.2`
* Updated `io.github.skyglass.ddc:ddc-database-spi:0.1.0` to `0.1.1`
* Updated `io.github.skyglass.ddc:ddc-errors:0.1.0` to `0.1.1`
* Updated `io.github.skyglass.ddc:ddc-identity-spi:0.1.0` to `0.1.1`
* Updated `io.github.skyglass.ddc:ddc-model:0.1.0` to `0.1.1`
* Added `io.github.skyglass.ddc:ddc-object-storage:0.1.1`
* Added `io.micrometer:micrometer-core:1.17.2`
* Added `io.swagger.core.v3:swagger-core-jakarta:2.2.55`
* Added `io.swagger.core.v3:swagger-models-jakarta:2.2.55`
* Added `org.antlr:antlr4-runtime:4.13.2`
* Added `org.apache.ratis:ratis-client:3.3.1`
* Added `org.apache.ratis:ratis-common:3.3.1`
* Added `org.apache.ratis:ratis-grpc:3.3.1`
* Added `org.apache.ratis:ratis-proto:3.3.1`
* Added `org.apache.ratis:ratis-server-api:3.3.1`
* Added `org.apache.ratis:ratis-server:3.3.1`
* Added `org.apache.ratis:ratis-thirdparty-misc:1.1.1`
* Added `org.eclipse.jetty.websocket:jetty-websocket-jetty-api:12.1.14`
* Added `org.eclipse.jetty.websocket:jetty-websocket-jetty-server:12.1.14`
* Added `org.eclipse.jetty:jetty-http:12.1.14`
* Added `org.springdoc:springdoc-openapi-starter-common:3.1.1`
* Added `org.springframework.vault:spring-vault-core:4.1.2`
* Added `tools.jackson.core:jackson-core:3.1.7`
* Added `tools.jackson.core:jackson-databind:3.1.7`

#### Runtime Dependency Updates

* Added `com.github.therapi:therapi-runtime-javadoc:0.15.0`
* Updated `io.github.skyglass.ddc:ddc-database-postgresql:0.1.0` to `0.1.1`
* Updated `io.github.skyglass.ddc:ddc-identity-keycloak:0.1.0` to `0.1.1`
* Added `org.apache.ratis:ratis-metrics-default:3.3.1`
* Added `org.springdoc:springdoc-openapi-starter-webmvc-ui:3.1.1`

#### Test Dependency Updates

* Added `com.github.docker-java:docker-java-api:3.7.1`
* Added `com.nimbusds:nimbus-jose-jwt:10.11`
* Added `io.github.skyglass.ddc:ddc-cloudbeaver:0.1.1`
* Added `io.github.skyglass.ddc:ddc-jdbc:0.1.1`
* Updated `io.github.skyglass.ddc:ddc-test-support:0.1.0` to `0.1.1`
* Added `org.awaitility:awaitility:4.3.0`
* Added `org.junit.platform:junit-platform-suite-api:6.0.3`
* Added `org.testcontainers:testcontainers:2.0.5`

### Demo application

#### Compile Dependency Updates

* Updated `io.github.skyglass.ddc:ddc-client:0.1.0` to `0.1.1`
* Updated `io.github.skyglass.ddc:ddc-composer:0.1.0` to `0.1.1`
* Added `io.github.skyglass.ddc:ddc-model:0.1.1`

### Coverage report

#### Compile Dependency Updates

* Added `io.github.skyglass.ddc:ddc-client:0.1.1`
* Added `io.github.skyglass.ddc:ddc-composer:0.1.1`
* Added `io.github.skyglass.ddc:ddc-database-postgresql:0.1.1`
* Added `io.github.skyglass.ddc:ddc-database-spi:0.1.1`
* Added `io.github.skyglass.ddc:ddc-demo:0.1.1`
* Added `io.github.skyglass.ddc:ddc-errors:0.1.1`
* Added `io.github.skyglass.ddc:ddc-gateway:0.1.1`
* Added `io.github.skyglass.ddc:ddc-identity-keycloak:0.1.1`
* Added `io.github.skyglass.ddc:ddc-identity-spi:0.1.1`
* Added `io.github.skyglass.ddc:ddc-jdbc:0.1.1`
* Added `io.github.skyglass.ddc:ddc-model:0.1.1`
* Added `io.github.skyglass.ddc:ddc-object-storage:0.1.1`

#### Plugin Dependency Updates

* Added `org.antlr:antlr4-maven-plugin:4.13.2`
* Added `org.apache.maven.plugins:maven-clean-plugin:3.5.0`
* Added `org.apache.maven.plugins:maven-compiler-plugin:3.14.1`
* Added `org.apache.maven.plugins:maven-dependency-plugin:3.11.0`
* Added `org.apache.maven.plugins:maven-deploy-plugin:3.1.4`
* Added `org.apache.maven.plugins:maven-enforcer-plugin:3.6.2`
* Added `org.apache.maven.plugins:maven-failsafe-plugin:3.6.1`
* Added `org.apache.maven.plugins:maven-install-plugin:3.1.4`
* Added `org.apache.maven.plugins:maven-jar-plugin:3.4.2`
* Added `org.apache.maven.plugins:maven-pmd-plugin:3.28.0`
* Added `org.apache.maven.plugins:maven-resources-plugin:3.3.1`
* Added `org.apache.maven.plugins:maven-site-plugin:3.21.0`
* Added `org.apache.maven.plugins:maven-surefire-plugin:3.6.1`
* Added `org.apache.maven.plugins:maven-toolchains-plugin:3.2.0`
* Added `org.codehaus.mojo:flatten-maven-plugin:1.7.3`
* Added `org.itsallcode:openfasttrace-maven-plugin:3.1.0`
* Added `org.jacoco:jacoco-maven-plugin:0.8.15`
* Added `org.springframework.boot:spring-boot-maven-plugin:4.1.2`
