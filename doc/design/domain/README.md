# Domain Model and Specifications

The domain model of each bounded context, with its requirements and executable scenarios (ADR-9). Each context folder
holds the following files:

* `feature.md`: the feature item and the index of the context's requirements;
* `model.md`: the building blocks and the Code Mapping table (ADR-18);
* `glossary.md`, `entity_model_relationship.md`, and `use_cases.md` (ADR-10);
* `requirements/<requirement>/requirement.md` and `<use-case>/scenarios.feature`; a product-wide requirement in
  `doc/design/domain/requirements/global/<requirement>/`, and a security requirement that no context owns in
  `doc/design/domain/requirements/security/<requirement>/`, each with its use cases' scenarios beside it;
* `domain/<class>.md` and `<class>.feature` for domain classes with business rules (ADR-41), added by the issue that
  implements them;
* `processes/`: the domain processes (ADR-33).

| Context | Module | Milestone |
|---|---|---|
| [Composition](composition/model.md) | `ddc-composer` (build time) and the generated repositories | OS-1 |
| [Statement Intake](statement-intake/model.md) | `ddc-gateway` `intake` | OS-1 |
| [Access](access/model.md) | `ddc-gateway` `access` | OS-1 |
| [Operations](operations/model.md) | `ddc-gateway` `operations` | OS-1 |
| [Replication](replication/model.md) | `ddc-gateway` `replication` | OS-1, promotion OS-2 |
| [Write Intake](write-intake/model.md) | `ddc-gateway` `writeintake` | OS-1 |

See the [context map](context_map.md), the [glossary](glossary.md), the [actors](actors.md), the
[use cases](use_cases.md), and the [entity model](entity_model_relationship.md).
