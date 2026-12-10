# Plug In Database Providers

`req~plug-in-database-providers~1`

The gateway must find the database providers installed beside it, show in its readiness which providers an instance found, and refuse to start, with an error code and a mitigation, when a reference names a provider that is not installed, when two providers claim the same name, or when a provider cannot be loaded.

Status: proposed

Covers:
- `feat~statement-intake~1`

Needs: scn
