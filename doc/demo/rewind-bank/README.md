# Rewind Bank

The demo and driving example of Domain-Driven Composer: a small bank in which customers open accounts, deposit,
withdraw, transfer money to each other, and earn interest. Every OS-1 issue delivers its slice of Rewind Bank first,
and the product is built from what Rewind Bank needs (`doc/design/testing_strategy.md`).

## The story

1. **Bank:** Anna opens `acc-42`, deposits 100, and transfers 50 to Bob's `acc-7`; month-end interest is 10%.
2. **Back in time:** what was Anna's balance before Tuesday's transfer? One SQL query, or `replay(id, upTo)`.
3. **A cascading correction:** the deposit was 1000, not 100. The bank corrects it; the transfer and the interest are
   replayed, and Anna has 1045 instead of 55. What the bank believed before stays readable.
4. **Dead letters:** the opposite mistake (1000 recorded instead of 100) makes a later withdrawal overdraw. It is
   parked, with every later event of the account, for an administrator to allow an overdraft or reverse it. Refused
   feed messages and undeliverable channel events are dead letters too.
5. **Replication:** every step reaches `pg-replica`, with a chained checksum; a direct write there is detected.
6. **Two clients:** `bank-app` uses the generated repositories; `payments-feed` sends event-sourcing messages.
7. **Evolution:** version 2 adds a currency; version 1 readers and messages keep working.
8. **Scale:** two stateless `bank-app` instances and the gateway's pooling and read routing serve many customers.

## Layout

* [feature.md](feature.md) and the requirements under [requirements/](requirements/), one `scenarios.feature` each
* [model.md](model.md): the aggregates, commands, events, and rules the composer generates the model from (ADR-82)
* [glossary.md](glossary.md), [entity_model_relationship.md](entity_model_relationship.md)
* [domain/](domain/): the `dom` items and the rule scenarios of `Account` and `Transfer` (ADR-41)

Each scenario carries the test levels that run it: `@domain`, `@integration`, `@component` (ADR-97).
