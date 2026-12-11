package io.github.skyglass.ddc.jdbc;

import java.sql.SQLFeatureNotSupportedException;

import io.github.skyglass.ddc.errors.ErrorMessage;

/** The refusal of a JDBC feature the driver does not offer. */
final class Unsupported {
    private Unsupported() {
    }

    /**
     * @param feature the JDBC method, such as {@code ResultSet.absolute}
     * @return the refusal, with SQLSTATE {@code 0A000}
     */
    static SQLFeatureNotSupportedException feature(final String feature) {
        return new SQLFeatureNotSupportedException(ErrorMessage.error("E-JDBC-1")
                .message("The driver does not support {{feature|uq}}.", feature)
                .mitigation("See the user guide's driver page for what the driver offers.").toString(), "0A000");
    }
}
