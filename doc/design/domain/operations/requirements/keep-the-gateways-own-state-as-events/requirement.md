# Keep the Gateway's Own State as Events

`req~keep-the-gateways-own-state-as-events~1`

The gateway must persist its own state (configuration settings, subscribers, the reference role, administrator actions) as event-sourced aggregates with the repositories the composer generates, in the configuration database: every change is an event, the current configuration is the state derived from them, and an administrator can read the configuration as of any past time and rebuild it by replaying.

Status: proposed

Covers:
- `feat~operations~1`

Needs: scn
