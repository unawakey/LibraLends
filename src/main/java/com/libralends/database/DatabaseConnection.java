package com.libralends.database;

import java.io.IOException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public final class DatabaseConnection {

    private DatabaseConnection() {
    }

    public static Connection getConnection() throws SQLException {
        try {
            DatabaseConfig config = new DatabaseConfig();

            return DriverManager.getConnection(
                    config.getUrl(),
                    config.getUsername(),
                    config.getPassword()
            );
        } catch (IOException e) {
            throw new SQLException(
                    "Unable to read database configuration.", e
            );
        }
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
