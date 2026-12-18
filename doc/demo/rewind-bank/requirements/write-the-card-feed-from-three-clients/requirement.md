# Write the Card Feed from Three Clients

`req~rewind-bank.write-the-card-feed-from-three-clients~1`

Rewind Bank's three clients must each be able to write into the schema `card_feed` synchronously and asynchronously
through the gateway, each with its own driver and login: "payments-feed" in Java, a Python reconciliation script, and
a Go settlement tool. Each chooses the write mode per transaction with the marker, and sees its asynchronous write
applied with `SHOW GATEWAY OUTCOME`.

The gateway's own scenarios prove each client today with the teller and the schema `transfers`
(`write-synchronously-and-asynchronously-with-three-clients`): a synchronous write
(`scn~write-intake.write-mode-dispatcher-answers-a-synchronous-write-with-the-databases-answer~1`) and an asynchronous
one (`scn~write-intake.write-mode-dispatcher-answers-an-asynchronous-write-once-it-is-durable~1`) of each client, and the user guide's
example of every client (`scn~write-intake.write-mode-dispatcher-runs-the-user-guides-example-of-every-client~1`).
These scenarios run once the demo application has its three clients.

Status: proposed

Covers:
- `feat~rewind-bank~1`

Needs: scn
