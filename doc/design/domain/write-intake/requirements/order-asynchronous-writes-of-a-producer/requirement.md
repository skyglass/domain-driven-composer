# Order Asynchronous Writes of a Producer

`req~order-asynchronous-writes-of-a-producer~1`

A client that sends its asynchronous writes at least once must be able to rely on their order and on not losing one
between two others: it names itself as a producer, `/* sgc: async key='…' producer='payments-feed' epoch='1' seq='17' */`,
and the gateway takes each producer's writes into a schema only in its sequence, from 1 in each epoch. A repeat with
the same idempotency key is a resend and gets the first answer; a repeat with another key and a gap are refused with an
error code that names the expected sequence number, and the gap as retryable, so the producer resends what is missing;
the gateway never holds a write back to wait for one. A write with a higher epoch fences the producer's older epoch,
whose later writes are refused, so a replaced instance of the producer cannot interleave with its successor. A
producer has at most `sgc.gateway.buffer.producer-max-in-flight` transactions accepted and not yet applied, counted in
the whole instance group, and a write beyond it is refused as retryable. Nothing of a refused write enters the write
log. A producer's sequence is kept per role and schema, because the gateway orders writes only within one schema's log.

Status: draft

Covers:
- `feat~write-intake~1`

Needs: scn, thrt
