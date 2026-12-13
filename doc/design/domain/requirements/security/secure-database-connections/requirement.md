# Secure Database Connections

`req~secure-database-connections~1`

Every connection the service opens to a PostgreSQL database must validate the
server's TLS certificate, by a trusted CA or a pinned certificate
fingerprint; disabling validation must be possible only with an explicit
development setting, never in production. Database credentials must come
from external secrets, be resolved only when a connection opens, and never
appear in configuration values, logs, errors, or API responses.

Status: proposed

Covers:
- `feat~domain-driven-composer~1`

Needs: scn

