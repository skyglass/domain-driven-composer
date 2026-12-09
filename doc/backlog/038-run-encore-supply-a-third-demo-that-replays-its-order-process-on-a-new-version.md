# Run Encore Supply, a Third Demo That Replays Its Order Process on a New Version

**Milestone:** OS-1

## Goal

Show, on a running shop, that a business process can change while orders are in it: Encore Supply processes orders with
invoices, stock, payment, and shipping; a new version of its order process adds, changes, and deletes steps; it is
released in one step: every running order is drained out of the old version, reverted to the beginning of its process
with its effects compensated, and replayed in the new version, until no order is left in the old one, with nothing lost and nothing taking effect twice (ADR-174,
maintainer, 2026-12-09: "show how all orders in the process execute compensating steps, are reverted in time to the
beginning of the process and then replayed the steps in the new process").

## Design (proposed, to be confirmed with the maintainer)

* **The story** (`doc/demo/encore-supply/`, built as `doc/demo/rewind-bank/` was, with an event-storming timeline,
  ADR-122), on one screen per step for the operator Ada and the customer Chris:
  1. Chris places orders; `OrderProcess` v1 runs: reserve stock, issue the invoice, charge the payment, book the
     shipment, end. Six orders stand at different steps: just placed, stock reserved, invoiced, paid, shipped, completed.
  2. The shop changes its process. v2: **adds** a fraud check above 500.00 before the payment; **changes** the payment
     into an authorization before shipping and a capture after it; **deletes** the separate paper-invoice step, whose
     invoice now goes out by e-mail with the shipment.
  3. One release ships v2 inactive beside v1, and `payments` accepts the new authorization and capture commands in the
     same release. The preview shows, per running order, the steps kept, reverted, compensated, and new.
  4. Ada activates v2 (`DefinitionActivated`). Every running order is drained out of v1 and replayed in v2: rewound to
     before its first step, its input events replayed in v2, and compared with what v1 did:
     * steps v2 does the same are kept by their idempotency key and not sent again (the stock reservation);
     * steps only v1 did are reverted: the paper invoice is voided by a credit note (a reversing event of `Invoice`),
       the charge is refunded through the payment provider (a compensating transaction with its own key);
     * steps only v2 does run once: the fraud check, the authorization;
     * the shipped order keeps its shipment (marked irreversible) and gets only its capture; the completed order is left
       as it is.
  5. Events that arrive during the re-run (a payment reply, a carrier update) wait in the order's mailbox and are applied
     after it, in v2.
  6. The order view counts the orders still in v1 until none is left; v1 then starts no order, and its appliers stay,
     so every order still replays and travels back in time. No expanding and contracting releases are needed for a
     process change (ADR-174, maintainer, 2026-12-09).
  7. Back in time: "what did order `o-4` look like at 10:05, before the upgrade, and at 10:20, after it?" is one SQL query
     on its history tables, or `replay(id, upTo)`; the audit shows who activated v2 and what each re-run did.
* **Contexts and aggregates:** `ordering` (`Order`, and `OrderProcess`, the process manager), `invoicing` (`Invoice`, with
  credit notes), `inventory` (`StockItem`, with reservations and releases), `payments` (`Payment`, in front of a payment
  provider stand-in that charges, authorizes, captures, and refunds by idempotency key), `shipping` (`Shipment`, with a
  carrier stand-in whose booked parcel cannot be recalled).
* **Model elements** (`derive-the-domain-model-from-acceptance-criteria`, listed, not written):
  * commands `PlaceOrder`, `ReserveStock`/`ReleaseStock`, `IssueInvoice`/`VoidInvoice`, `ChargePayment`/`RefundPayment`,
    v2 `CheckFraud`, `AuthorizePayment`/`CapturePayment`/`CancelAuthorization`, `BookShipment`;
  * events with versions and channels: `OrderPlaced`, `StockReserved`, `StockReleased`, `InvoiceIssued`,
    `CreditNoteIssued`, `PaymentCharged`, `PaymentRefunded`, `FraudChecked`, `PaymentAuthorized`, `PaymentCaptured`,
    `ShipmentBooked`, `OrderCompleted`, on the channels `orders`, `invoices`, `stock`, `payments`, `shipments`;
  * the process events of ADR-170 and ADR-174: `ProcessStarted`, `StepStarted`/`StepCompleted`, `BranchChosen`,
    `DefinitionActivated`, `ProcessRerun`, `StepReverted`, `StepCompensated`, `ProcessUpgraded`, `ProcessEnded`;
  * the upgrade drains and replays a deployed process in one release (`upgrade-a-deployed-domain-model`).
* **Clients:** `encore-app` (the contexts, generated repositories, the process manager), built and upgraded through
  `regenerate-the-domain-model`; the stand-ins of the payment provider and the carrier; the Compose file of Rewind Bank.
* **Security:** touches `accountability_compliance_and_auditability.md` (every activation, preview, and re-run is
  audited with who decided) and `data_at_rest_pii_and_local_persistence.md` (customer names and addresses in orders and
  invoices; no card data, only the payment provider's reference); no new threat.

## Dependencies

* `evolve-business-processes-without-breaking-running-instances`
* `coordinate-aggregates-with-process-managers-that-are-safe-to-replay`
* `run-the-first-orientation-scenario-with-rewind-bank`

## Demo Slice (Encore Supply)

E2E: `docker compose up`; steps 1 to 7 of the story: six orders at six positions are drained out of v1 and replayed in v2
while replies keep arriving; the preview, the reverts, the compensations, the replayed steps, the count of orders left
in v1 falling to zero, and the travel back in time are shown.

## Acceptance Criteria

* (`Slow`) The end-to-end scenario of Encore Supply passes on Compose, and its steps are in
  `doc/end_to_end_testing_scenarios.md`.
* Each of the six orders ends as its preview showed: kept steps not sent again, reverted steps reverted once,
  compensations run once, new steps run once, the shipped order's shipment kept, also when a reply or the activation is
  delivered twice.
* Every order's state before and after its re-run equals a replay of its events up to that time, and the history query
  shows both (ADR-95).
* After the activation no order remains in v1, and v1 starts none; every order's history still replays.
* The demo's model, its annotated Java, its domain schema, and its tables are generated by `regenerate-the-domain-model`.
* The user guide has a ten-minute path for Encore Supply.

## Tasks

- [ ] Write `doc/demo/encore-supply/` (story, event-storming timeline, context map, model, glossary, scenarios, and the
      process diagrams of v1 and v2).
- [ ] Generate `encore-app`'s model, write its rules, the reverters and compensations, and the two stand-ins.
- [ ] Write the release with both versions, the Compose file, and the end-to-end test.
- [ ] Write the user guide's ten-minute path.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Trace Targets

* dsn~process-definitions-evolve-by-replayed-upgrades~1
* the requirement of the demo's order process, written at the start of this issue

## Planning Audit

Overall: PENDING

Sources read: none yet; the first workflow step of this issue completes the audit.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PENDING | | |
| trace-targets-exist | REQUIRED | PENDING | | |
| dependencies-done | REQUIRED | PENDING | | |
| open-questions-resolved | REQUIRED | PENDING | | |
| scope-stays-in-bounds | FLAG | PENDING | | |
| failure-paths-tested | FLAG | PENDING | | |
| scales-without-architecture-change | FLAG | PENDING | | |
| events-stay-the-source-of-truth | FLAG | PENDING | | |
| built-as-the-gateways-own-client | FLAG | PENDING | | |
