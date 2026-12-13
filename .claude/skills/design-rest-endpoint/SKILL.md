---
name: design-rest-endpoint
description: Choose the HTTP shape of a REST endpoint - standard method or custom method, its target, field-mask PATCH, side effects, retry behavior, and long-running work - by the API Style Guide, ADR-25, and ADR-26. Use before writing or changing an endpoint in a backlog issue, a specification, or a controller, and when reviewing an API.
---

# Design a REST endpoint

[`doc/design/api_style_guide.md`](../../../doc/design/api_style_guide.md) holds the rules, and this skill applies them.
`CustomMethodArchitectureTest` and the Spectral ruleset enforce what they can see. What they cannot see, such as whether
an update starts a data copy, is checked here. Names follow the `naming` skill, and the controller stays thin
(`design-domain-architecture`).

## 1. Standard or custom method?

Ask in this order. The first yes decides:

1. **Does it only read?** `GET`: the collection, the item, or a read-only custom method such as `:findPosition`. If its input
   must stay out of URLs (personal data), it is a read-only `POST`, such as `history:search`.
2. **Does it do more than store this one resource?** This means it copies data, changes state, starts a transition, or
   calls another system. Then it is a custom method (`POST ...:{verb}`), even though an update could express it. Examples:
   `:pause`, `:changeTableFilter`, `:changePartitionColumns`, `:synchronize`.
3. **Does it create exactly one resource, readable afterward?** `POST` on the collection.
4. **Does it change stored fields only?** `PATCH` with a field mask (step 3).
5. **Does it remove exactly one resource?** `DELETE`.

A standard method that needs a second system is the warning sign: `PATCH` a field and something starts, or `POST` a resource
and rows get loaded. Split it, so that the standard method stores the resource and a custom method does the work.

Before you add a custom method, check that it is not hiding a wrong resource layout (a common action that a standard method
should cover).

## 2. A custom method (ADR-26)

* **HTTP:** `POST` or, when read-only, `GET`. Never `PATCH`, `PUT`, or `DELETE`, and never a slash before the verb.
* **Name:** imperative verb and noun, without a preposition or a question (`:previewTableFilter`, not `:previewForTable` or `:isValid`).
* **Target:** the resource when one is involved; the collection when several are; a parent when the whole parent is meant.
* **Answer:** document whether it returns the resource, a result, or an administration operation. Work that can outlast its
  request returns an operation.
* **Side effects:** document all of them in the Javadoc that becomes the OpenAPI description.
* **A repeated call is safe.** Decide how, and test it with a lost response:
  * the state is already reached: a no-op answering success (`:pause` on a paused target);
  * the request names what it acts on: `position` of `:skip`, because a retry must never skip the next failure;
  * or `Idempotency-Key`, when neither fits.
* **`If-Match`:** accept it on every state-changing custom method.

## 3. A `PATCH` (ADR-25)

* The controller takes the `UpdateMask`. The server infers it from the JSON tree before binding, because a record cannot tell
  absent from `null`, and the Java client always sends one.
* Only stored fields can be changed. `state`, `kind`, `etag`, and fields with their own custom method are output-only.
* Lists and maps are replaced as a whole. A resource of named settings is a typed nested object, never a map.
* A metadata command holds concrete values, never a mask or "reset to default" (ADR-67).
* An audit entry lists the paths, never the values.

## 4. Field or sub-resource

* **Exists once per parent:** a field by default. A singleton sub-resource only for size, different access, a different rate of change, or
  transitions of its own. It comes and goes with its parent: `GET`, possibly `PATCH` or a reset, and no `POST` or `DELETE`.
* **Exists many times, without a limit:** a paged collection, never a list inside the parent (`target-states` of a transaction).
* **At the root:** read-only. `/api/v1/admin/settings` is the only writable exception.
* **`etag`:** covers what clients configure, and no output-only field the system changes.

### Singleton sub-resources

Keep data as a parent property by default. Split one inherent component into a
singleton child only when its size/complexity, access control, or update rate
needs an independently addressable isolation boundary. Record the reason; a
different Java class, table, or DTO alone is not a reason.

* A singleton has exactly one full-resource parent and a stable derived
  resource name such as `drivers/{driverId}/location`; it is never global,
  listable, explicitly created, explicitly deleted, or the parent of another
  singleton.
* It exists with its parent, using documented useful defaults. `GET` and
  partial `PATCH` address the singleton's own resource name. `POST`/Create,
  `DELETE`, and List do not exist. Do not set non-default singleton data as a
  side effect of creating or patching the parent.
* Parent deletion removes the singleton only when that deletion completes.
  Thus soft deletion and a long-running parent deletion retain it until the
  parent is actually gone. If restoring defaults is useful, offer a safe,
  idempotent `:reset` custom method rather than deleting it.
* Parent and singleton updates are deliberately not one transaction. State
  the resulting consistency rule, retry/idempotency behaviour, defaults, and
  the independent authorization/ETag policy in the use case and scenarios.
  If atomic parent-plus-component updates are essential, keep it a property
  or model a different aggregate/resource boundary.

### Cross-resource references

* A static reference field names the target plus `Id` (`authorId`), carries
  the target's canonical identifier representation, and documents the target
  resource and optionality. Do not expose an ORM object graph as the API
  contract.
* A dynamic reference uses both `targetId` and `targetType`; `targetType`
  identifies the permitted resource type namespace. Do not overload one
  untyped `id` field with multiple target kinds.
* A `DELETE` remains atomic and normally does not rewrite every referencing
  resource. Define the observable result of a deleted, moved, unauthorized,
  or temporarily unavailable target (for example, an absent resolution or a
  typed not-found result), and cover it with a scenario.
* A response may include a foreign-resource copy only as an explicitly named
  projection/snapshot. State its source of truth, freshness guarantee or
  staleness limit, update path, and whether clients may write it. A standard
  update of the parent must never mutate the foreign resource through that
  copy; use the target's endpoint or a custom method with documented side
  effects instead.

### Association resources

For a many-to-many relationship, use an explicit association resource only
when the relationship has its own lifecycle, metadata, access policy, or needs
to be individually addressed. Do not expose a join table merely because one
exists. Name the association for its domain meaning (`Membership`,
`Enrollment`), not `UserGroup` unless no more meaningful term exists.
An ORM collection, database join table, or current endpoint shape is evidence
to examine, not the resource design: record how it maps to the chosen domain
relationship or leave a visible model gap.

* Create joins its two resources; delete removes that association; list is
  required. Get and PATCH are present when relationship metadata must be read
  or changed. The associated `<left>Id` and `<right>Id` are output-only after
  creation; changing either means delete and create a different association.
* Define a uniqueness constraint over the associated identity pair. A second
  create for the same pair returns `409 Conflict` (or the documented
  idempotent equivalent), even when its resource ID differs. Scenarios prove
  that constraint and each mutable metadata rule.
* List the association collection with typed filters. Provide read-only alias
  collections below either related resource only for frequent, unambiguous
  questions; aliases do not create a second association or ownership path.
* Choose and document referential-integrity behavior before either related
  resource can be deleted. Normally restrict deletion with a typed
  precondition failure, or allow deletion and make the dangling association
  observable. Never silently cascade a high-cardinality association set or
  rewrite every association to null.

### Implicit associations with add/remove custom methods

Prefer this lighter alternative to an association resource only when the
relationship has no independent metadata, lifecycle, authorization, or
addressable identity. Choose one managing resource from the domain authority,
not from the current table or API shape. Its aggregate is the only writer.

* Use `POST /<managers>/{managerId}/<associated>:add` and `:remove`; each
  request carries only the associated canonical `<associated>Id`, never a
  mutable copy of the associated resource.
* Expose `GET /<managers>/{managerId}/<associated>` as the managed view and,
  only when it answers a frequent unambiguous question, a read-only reverse
  alias. Neither list is a second writer or an implicit association resource.
* Under ADR-26, repeated add/remove is safe: adding an existing association
  or removing an absent one is a successful no-op. Test a retry after a lost
  response. Do not adopt a `409`/`412` convention from another API without an
  explicit project decision that supersedes this retry rule.
* State the missing/deleted-endpoint behavior and concurrency/`If-Match`
  policy. If relationship metadata, history, per-relationship authorization,
  or an individually addressable lifecycle becomes necessary, replace this
  representation with an explicit association resource.

### Polymorphic resources

Use one collection with an immutable output-only `kind` only when clients
meaningfully list all variants together and the standard methods, ownership,
authorization, lifecycle, and retry rules are the same for every variant. A
shared Java interface, DTO, table, or superficially similar noun is evidence
to examine, not a reason to merge resources. If variants have different
standard-method behavior or independent evolution, model separate resources.

* The resource documents common fields plus the kind-specific required and
  meaningful fields. Validate required values for its `kind`; follow the API
  style guide's ignored-unknown-field behavior for irrelevant input rather
  than silently giving it cross-kind meaning.
* Treat `kind` as immutable: changing it creates a different resource and can
  invalidate consumers' assumptions. Add a new kind compatibly and document
  unknown-kind behavior for clients before publishing it.
* A standard or custom endpoint targets one resource collection. Do not add
  a generic `GetResource`, `DeleteResource`, or `:operate` method accepting
  arbitrary resource kinds: differences in lifecycle, errors, soft deletion,
  and authorization must remain free to evolve per resource.

## 5. Long-running work (ADR-28)

* **Return an operation** when work can outlast its request, with `202` and `Location`. A feature never gets a lifecycle of its own.
* **Check bad input first:** it answers a problem response and creates no operation. Later failures are `error` on the operation,
  and `GET` still answers `200`.
* **`metadata` in real units:** rows, tables, and positions. A percentage only for a fixed total.
* **Cancel:** document the irreversible boundary, remove what you can, and name the rest in `metadata.leftovers`.
* **A result that must last** is its own resource, recording the configuration it ran with; the operation only points to it.
* **On-demand or job (ADR-29):** one-off work is an on-demand method. Work that recurs, or that an operator should repeat without choosing its
  configuration, is a `kind` of job, in the same configuration shape. Maintenance that protects data stays a setting.
* **Pause:** declare the boundaries an action can stop and resume at
  (`pause-administration-operations-while-a-dependency-is-unavailable`). A promotion never pauses.

## 6. For a client

* **One screen, one call:** a screen of the operator UI that needs several resources gets one read use case and one endpoint
  (ADR-27), like `GET /api/v1/log/status`, so that its values come from one moment. Never add a service for this.
* **A new channel:** another transport is a class marked `@ChannelAdapter` in `internal.adapter.<technology>`, calling the same
  use cases, without domain types or ports.
* **Another client with its own needs:** its backend-for-frontend lives with that client and uses the published client.

## 7. Check

- [ ] The use case exists and has one name (ADR-15), and its scenarios cover a retry for a state-changing method.
- [ ] `CustomMethodArchitectureTest`, `ChannelAdapterArchitectureTest`, and `ThinRestControllerArchitectureTest` pass.
- [ ] The endpoint is in the backlog issue's scope, the user guide if producers see it, and the OpenAPI file.

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.
