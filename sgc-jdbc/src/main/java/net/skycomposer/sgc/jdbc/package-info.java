/**
 * The gateway's JDBC driver ({@code jdbc:sgc://host[:port]/database?provider=postgresql}): a thin driver over the
 * gateway's database-neutral WebSocket protocol, with the client's own login; types, metadata, and errors are the
 * database's (ADR-153). It runs on Java 17 and depends on nothing but the JDK, Jackson, and the error codes.
 */
package net.skycomposer.sgc.jdbc;
