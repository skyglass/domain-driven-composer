# Connect with the JDBC Driver

`req~connect-with-the-jdbc-driver~1`

A Java application or a JDBC tool must be able to connect to the gateway with the product's JDBC driver: one URL that lists several gateway instances, password or token login, failover to another instance, and the event-sourcing messages of the gateway, while the database-specific work is delegated to the plugin's own driver.

Status: proposed

Covers:
- `feat~statement-intake~1`

Needs: dsn, scn
