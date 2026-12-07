# Skip Side Effects on Replay

`req~skip-side-effects-on-replay~1`

An event handler whose effect leaves the database, such as sending a notification, must be markable `@SkipOnReplay`, so that a reset, a rebuild, a correction, or a dead-letter retry recomputes every derived table but never repeats an outside effect; a handler that is not marked must be safe to repeat.

Status: proposed

Covers:
- `feat~composition~1`

Needs: scn
