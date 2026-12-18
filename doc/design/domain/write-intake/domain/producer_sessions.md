# Producer Sessions

`dom~producer-sessions~1`

Producer Sessions keeps, for each role, producer, and schema, the highest epoch and the last sequence number the write
log took, and the positions of the producer's transactions not applied yet, as the instance group commits them, so every
instance decides alike (`order-buffered-writes-with-producer-sessions-and-deadlines`, ADR-149). A write that is not a
resend of a remembered key is decided in commit order:

* in the session's epoch, the next sequence number is taken; a number already taken is refused with `22023` and
  `E-SGC-136`, and a number beyond the next one with the retryable `55000` and `E-SGC-135`; both name the expected
  number;
* a higher epoch fences the older one and starts its sequence at 1; a lower epoch is refused with `55000` and
  `E-SGC-137`;
* a write while the producer has `producer-max-in-flight` transactions in the schema not applied yet is refused with the
  retryable `53400` and `E-SGC-138`; an applied position frees them.

Each schema keeps its own sequence of a producer, and a producer of another role is another producer. A refused write
changes nothing. The log keeps 100,000 producer sessions; beyond that, it forgets the one whose last write is oldest
and that has nothing in flight; that producer is then refused with `E-SGC-135` naming 1, and starts again from
sequence number 1 in a higher epoch. Its rules are the scenarios of [producer_sessions.feature](producer_sessions.feature), run by
`ProducerSessionsDomainAcceptanceTest`.

Needs: scn
