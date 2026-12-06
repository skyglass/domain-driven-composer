/**
 * The JDBC driver of the gateway ({@code jdbc:ddc://host1,host2/database}): it adds failover between gateway instances,
 * token login, and event-sourcing messages, and delegates the database's protocol to the driver of the database plugin.
 */
package io.github.skyglass.ddc.jdbc;
