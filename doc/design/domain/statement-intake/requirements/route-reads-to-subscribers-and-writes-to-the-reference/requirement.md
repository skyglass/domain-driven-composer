# Route Reads to Subscribers and Writes to the Reference

`req~route-reads-to-subscribers-and-writes-to-the-reference~1`

The gateway must send every write and every statement of an explicit transaction to the reference, and may send a read-only statement outside a transaction to a subscriber that has applied at least the last write of the session, so that reads scale out while every client still reads its own writes; when no subscriber is caught up, or a statement cannot be proven read-only, it goes to the reference.

Status: proposed

Covers:
- `feat~statement-intake~1`

Needs: scn
