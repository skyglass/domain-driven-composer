# Remembered Key

`dom~remembered-key~1`

The write log remembers each idempotency key of a schema with the ID of its first transaction and the digest of that
transaction (refuse-a-resend-that-is-not-the-same-transaction). The digest covers the transaction's statements as the
client sent them, their bound values in their text form, the session's search path, and the session's role, so the
same change sent again has the same digest, and anything else, another client's role included, has another. A
transaction whose key the log remembers is a resend when its digest is the remembered one, and is then answered with
the first transaction's ID and adds nothing, also after that transaction became a dead letter. A key remembered
before digests were kept is a resend too, as before. Any other transaction under the key is refused with SQLSTATE
`22023` and `E-SGC-131`, which names the key only, never the first transaction's ID or its statements. The instance
group's order decides which transaction is first, so every instance answers alike. Its rules are the scenarios of
[remembered_key.feature](remembered_key.feature), run by `RememberedKeyDomainAcceptanceTest`.

Needs: scn
