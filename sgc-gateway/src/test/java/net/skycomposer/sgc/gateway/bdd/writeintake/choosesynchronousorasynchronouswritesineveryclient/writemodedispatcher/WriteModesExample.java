package net.skycomposer.sgc.gateway.bdd.writeintake.choosesynchronousorasynchronouswritesineveryclient.writemodedispatcher;

import java.io.PrintStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/** Write synchronously and asynchronously through the gateway with PostgreSQL's JDBC driver. */
public final class WriteModesExample {
    private WriteModesExample() {
    }

    public static void main() throws SQLException {
        final int transfer = Integer.parseInt(System.getenv().getOrDefault("TRANSFER_ID", "1001"));
        final String url = "jdbc:postgresql://" + System.getenv("SGC_HOST") + ":"
                + System.getenv().getOrDefault("SGC_PORT", "5432") + "/rewind-bank?sslmode=verify-full&sslrootcert="
                + System.getenv("SGC_CA") + "&channelBinding=disable";
        write(url, System.getenv("SGC_USER"), System.getenv("SGC_PASSWORD"), transfer,
                System.getenv().getOrDefault("TRANSFER_KEY", "transfer-" + (transfer + 1)), System.out);
    }

    static void write(final String url, final String user, final String password, final int transfer,
            final String key, final PrintStream out) throws SQLException {
        try (Connection connection = DriverManager.getConnection(url, user, password);
                Statement statement = connection.createStatement()) {
            final int synchronous = statement.executeUpdate(
                    "/* sgc: sync */ INSERT INTO transfers.transfer (id, amount) VALUES (" + transfer + ", 10)");
            out.println("synchronous: " + synchronous + " row");

            final int asynchronous = statement.executeUpdate("/* sgc: async key='" + key
                    + "' */ INSERT INTO transfers.transfer (id, amount) VALUES (" + (transfer + 1) + ", 10)");
            out.println("asynchronous: " + asynchronous + " rows, " + statement.getWarnings().getMessage());

            try (ResultSet outcome = statement.executeQuery("SHOW GATEWAY OUTCOME '" + key + "' WAIT '10 s'")) {
                outcome.next();
                out.println("outcome: " + outcome.getString("state"));
            }
        }
    }
}
