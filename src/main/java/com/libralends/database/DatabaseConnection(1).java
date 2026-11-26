import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class DatabaseConnection {
    
    
    private static final String HOST = "localhost";
    private static final int PORT = 3306;
    private static final String DATABASE = "library_db"; // ← YOUR DB NAME HEREEE
    private static final String USER = "root";
    private static final String PASSWORD = "";
    
    private static Connection connection = null;
    
    
    private static String getConnectionURL() {
        return String.format("jdbc:mysql://%s:%d/%s?useSSL=false&serverTimezone=UTC",
                             HOST, PORT, DATABASE);
    }
    
    
    public static Connection getConnection() {
        try {
            
            if (connection == null || connection.isClosed()) {
                connection = DriverManager.getConnection(getConnectionURL(), USER, PASSWORD);
                System.out.println("✅ Database connected successfully!");
            }
            return connection;
        } catch (SQLException e) {
            System.err.println("Connection Error: " + e.getMessage());
            System.out.println("Check: Is MySQL running? Correct database name? Password?");
            return null;
        }
    }
    
    
    public static void closeConnection() {
        try {
            if (connection != null && !connection.isClosed()) {
                connection.close();
                connection = null;
                System.out.println("Database connection closed.");
            }
        } catch (SQLException e) {
            System.err.println("Error closing connection: " + e.getMessage());
        }
    }
    
     
    public static boolean testConnection() {
        Connection testConn = getConnection();
        boolean success = testConn != null;
        if (success) {
            System.out.println("SUCCESS: Connected to database: " + DATABASE);
        }
        return success;
    }

    // Quick test — run this once to verify everything works!
    public static void main(String[] args) {
        System.out.println("Testing database connection...");
        System.out.println("Host: " + HOST + ":" + PORT);
        System.out.println("Database: " + DATABASE);
        System.out.println("User: " + USER);
        System.out.println();
        
        if (testConnection()) {
            System.out.println("\nAll good — ready to use!");
        } else {
            System.err.println("\nCould not connect. Check your settings above.");
        }
    }
}
