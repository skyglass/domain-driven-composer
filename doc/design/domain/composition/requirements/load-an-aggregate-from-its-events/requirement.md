# Load an Aggregate from Its Events

`req~load-an-aggregate-from-its-events~1`

A client application must load an aggregate through its generated domain repository, rebuilt from the events of its stream in version order; an unknown identity must load as absent.

Status: proposed

Covers:
- `feat~composition~1`

Needs: scn
