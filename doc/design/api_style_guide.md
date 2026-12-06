# API Style Guide

The rules of every endpoint of the admin REST API (ADR-24, `design-rest-endpoint`):

* Resource-oriented paths under `/v1`, in plural kebab case: `/v1/settings/{setting}`,
  `/v1/administrator-actions`.
* Standard methods only store their resource: `GET`, `PATCH` with an update mask (ADR-25), `DELETE`. Anything else is
  a custom method `POST /v1/...:verb` with a request ID, safe to repeat (ADR-26).
* Lists are paginated with `pageSize` and `pageToken`.
* Errors are problem details with `errorCode` and `mitigations` (ADR-16, ADR-48).
* Fields are lower camel case. Times are RFC 3339 in UTC.
