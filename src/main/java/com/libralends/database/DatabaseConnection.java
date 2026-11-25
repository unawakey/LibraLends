package com.libralends.database;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Opens JDBC connections using settings supplied by the application.
 */
public final class DatabaseConnection {

    private DatabaseConnection() {
    }

    /**
     * Opens a connection that the caller must close.
     *
     * @param url the JDBC database URL
     * @param username the database account name
     * @param password the database account password
     * @return an open JDBC connection
     * @throws SQLException if JDBC cannot open the connection
     */
    public static Connection open(String url, String username, String password) throws SQLException {
        return DriverManager.getConnection(url, username, password);
    }
}
