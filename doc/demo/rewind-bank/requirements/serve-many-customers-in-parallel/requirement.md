# Serve Many Customers in Parallel

`req~rewind-bank.serve-many-customers-in-parallel~1`

The bank must serve many customers in parallel from a configured number of stateless `bank-app` nodes and several gateway instances, with consumer groups split across the nodes, writes in parallel without table locks, no lost update, and the totals preserved.

Status: proposed

Covers:
- `feat~rewind-bank~1`

Needs: scn
