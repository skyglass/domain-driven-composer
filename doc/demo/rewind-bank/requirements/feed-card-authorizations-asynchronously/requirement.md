# Feed Card Authorizations Asynchronously

`req~rewind-bank.feed-card-authorizations-asynchronously~1`

"payments-feed" must be able to write its card authorizations into the schema `card_feed` asynchronously, answered
once they are durable in the gateway's write log; Ben's report must read them after the apply, and a row with a broken
amount must become a dead letter for Ada while the later rows are applied.

The gateway's own scenarios prove each step with the teller and the schema `transfers` today
(`buffer-asynchronous-writes-of-a-schema-in-the-gateway`): the answer before the apply
(`scn~write-intake.asynchronous-write-acceptor-answers-once-the-batch-is-committed~1`), the rows after it
(`scn~log-apply.buffered-batch-applier-applies-many-transactions-in-one-commit~1`), and the dead letter with the rest of
its batch applied (`scn~log-apply.buffered-batch-applier-dead-letters-a-failing-transaction~1`). These scenarios run
once the demo application has its `payments-feed` client.

Status: proposed

Covers:
- `feat~rewind-bank~1`

Needs: scn
