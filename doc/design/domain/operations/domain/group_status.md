# Group Status

`dom~group-status~1`

A Group Status is what one instance knows of the instance group: its own peer, the leader it knows, the term, the
peers, and its role (ADR-196). An instance is ready only while it knows a leader, because without one nothing it
proposes can be acknowledged, and it leads only when it is the leader it knows. Its rules are the scenarios of
[group_status.feature](group_status.feature), run by `GroupStatusDomainAcceptanceTest`.

Needs: scn
