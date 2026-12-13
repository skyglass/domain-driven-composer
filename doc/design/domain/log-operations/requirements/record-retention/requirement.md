# Record Retention

`req~record-retention~1`

The gateway shall delete its operational records once they are older than a configurable retention, one week by
default: the dead letters of its journal listeners resolved for that long, and the completed publications of
its persisted domain events. Records that matter only for a time, such as the administrator actions, it shall delete
after a configurable retention of their own, one month by default for the administrator actions. It shall never delete a record that still needs work, an open dead letter of a listener
that keeps failing or an incomplete publication, and it shall purge on one instance at a time.

Status: proposed

Covers:
- `feat~log-operations~1`

Needs: scn
