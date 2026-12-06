# Crosscutting Concepts

* **Event sourcing everywhere:** applications and the gateway itself (ADR-77) store events as the truth and state as
  a derived, rebuildable view.
* **Error codes:** every message has a code and a mitigation (ADR-48).
* **No telemetry, no secrets in the repository** (ADR-49).
* **Time:** every recorded time is the database's commit time in UTC (`recorded_at timestamptz`).
* **Naming:** ADR-23 and the `naming` skill. Generated tables are `<aggregate>_event` and `<aggregate>_<target>_link` (raw, ADR-94), and `<aggregate>_state`, `<aggregate>_pit`,
  `<aggregate>_outbox`, and `<aggregate>_idempotency`.
