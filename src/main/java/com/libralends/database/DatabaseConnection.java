package com.libralends.database;

import java.io.IOException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public final class DatabaseConnection {

    private DatabaseConnection() {
    }

    /** Opens a JDBC connection using the configured settings. The caller closes it. */
    public static Connection getConnection() throws SQLException {
        DatabaseConfig config;
        try {
            config = new DatabaseConfig();
        } catch (IOException exception) {
            throw new SQLException(exception.getMessage(), exception);
        }
        return DriverManager.getConnection(config.getUrl(), config.getUsername(), config.getPassword());
    }

    public static void rollback(Connection connection, Exception failure) {
        try {
            connection.rollback();
        } catch (SQLException rollbackFailure) {
            // Keep the original error and attach the rollback error for debugging.
            failure.addSuppressed(rollbackFailure);
        }
    }
}
