package net.skycomposer.sgc.gateway.bdd.writeintake.choosesynchronousorasynchronouswritesineveryclient.writemodedispatcher;

import java.io.PrintStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * A producer that sends its asynchronous writes at least once: it resends a write whose answer was lost with the same
 * key and sequence number, and the gateway answers the resend as it answered the first.
 */
public final class ProducerResendExample {
    private ProducerResendExample() {
    }

    static void send(final String url, final String user, final String password, final String producer,
            final int firstTransfer, final PrintStream out) throws SQLException {
        final long epoch = System.currentTimeMillis();
        try (Connection connection = DriverManager.getConnection(url, user, password);
                Statement statement = connection.createStatement()) {
            out.println("first: " + write(statement, producer, epoch, 1, firstTransfer));
            out.println("resend: " + write(statement, producer, epoch, 1, firstTransfer));
            out.println("next: " + write(statement, producer, epoch, 2, firstTransfer + 1));
            try (ResultSet outcome = statement.executeQuery(
                    "SHOW GATEWAY OUTCOME '" + key(producer, epoch, 2) + "' WAIT '10 s'")) {
                outcome.next();
                out.println("outcome: " + outcome.getString("state"));
            }
        }
    }

    private static String write(final Statement statement, final String producer, final long epoch, final int seq,
            final int transfer) throws SQLException {
        statement.clearWarnings();
        statement.executeUpdate("/* sgc: async key='" + key(producer, epoch, seq) + "' producer='" + producer
                + "' epoch='" + epoch + "' seq='" + seq + "' */ INSERT INTO transfers.transfer (id, amount) VALUES ("
                + transfer + ", 10)");
        return statement.getWarnings().getMessage();
    }

    private static String key(final String producer, final long epoch, final int seq) {
        return producer + "-" + epoch + "-" + seq;
    }
}
