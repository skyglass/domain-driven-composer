package net.skycomposer.sgc.gateway.bdd.writeintake.choosesynchronousorasynchronouswritesineveryclient.writemodedispatcher;

import com.zaxxer.hikari.HikariDataSource;

/** A connection pool of the gateway's own JDBC driver, `sgc-jdbc`, as an application configures it. */
public final class SgcJdbcPoolExample {
    private SgcJdbcPoolExample() {
    }

    static HikariDataSource pool(final String host, final int port, final String ca, final String user,
            final String password) {
        final HikariDataSource pool = new HikariDataSource();
        pool.setJdbcUrl("jdbc:sgc://" + host + ":" + port + "/rewind-bank?sslrootcert=" + ca);
        pool.setUsername(user);
        pool.setPassword(password);
        return pool;
    }
}
