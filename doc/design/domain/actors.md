# Actors

The people and systems that take part in the business processes and use cases. Every actor is an OpenFastTrace item (`act~`, ADR-10): a use case covers the actors that start it or take part in it.

## Developer

`act~developer~1`

Writes the domain model of an application as annotated Java classes and its business rules as Gherkin scenarios, and builds the application with the composer.

Status: proposed

Needs: uc

## Client application

`act~client-application~1`

An application that saves and loads its aggregates with the generated domain repositories, and runs any other SQL, through the gateway with its own database login.

Status: proposed

Needs: uc

## Analyst

`act~analyst~1`

Reads events, the current state, and the state as of a time with plain SQL, through the gateway, with any SQL tool.

Status: proposed

Needs: uc

## Channel consumer

`act~channel-consumer~1`

A service that receives the events of a channel and confirms what it has processed.

Status: proposed

Needs: uc

## DBA

`act~dba~1`

Provides every database role, login, and grant, and maps OpenID subjects to database roles; the gateway never does.

Status: proposed

Needs: uc

## Administrator

`act~administrator~1`

Operates the gateway through its admin REST API: configuration, health, audit.

Status: proposed

Needs: uc

## Service instance

`act~service-instance~1`

One running gateway instance; several run at once and share the configuration database.

Status: proposed

Needs: uc

## Operator

`act~operator~1`

Observes the transaction log's status and each database's apply history, and changes nothing. Role `DDC_GATEWAY_OPERATOR`.

Status: proposed

Needs: uc

## Auditor

`act~auditor~1`

Reads what administrators did, and changes nothing. Role `DDC_GATEWAY_AUDITOR`.

Status: proposed

Needs: uc

## Anonymous caller

`act~anonymous-caller~1`

A request without a valid bearer token; always answered with `401`.

Status: proposed

Needs: uc
