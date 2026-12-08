# Open Sessions with the Client's Own Login

`req~open-sessions-with-the-clients-own-login~1`

The gateway must open each session with the login the client gives, forwarded to the reference database, and must hold no database credentials of its own for client sessions; a login the database refuses must be refused to the client the same way.

Status: proposed

Covers:
- `feat~statement-intake~1`

Needs: scn, thrt
