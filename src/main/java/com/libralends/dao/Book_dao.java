import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;


public class Book_dao {
    
    public static boolean add(String book_id, String book_title, String author_id,
                              String genre, String status) {
        
        String sql = "INSERT INTO book (book_id, book_title, author_id, genre, status) "
                   + "VALUES (?, ?, ?, ?, ?)";
        
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setString(1, book_id);
            pstmt.setString(2, book_title);
            pstmt.setString(3, author_id);
            pstmt.setString(4, genre);
            pstmt.setString(5, status);
            
            int rowsInserted = pstmt.executeUpdate();
            return rowsInserted > 0;
            
        } catch (SQLException e) {
            System.out.println("❌ Error adding book: " + e.getMessage());
            return false;
        }
    }
    
    
    public static boolean delete(String book_id) {
        
        String sql = "DELETE FROM book WHERE book_id = ?";
        
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setString(1, book_id);
            
            int rowsDeleted = pstmt.executeUpdate();
            return rowsDeleted > 0;
            
        } catch (SQLException e) {
            System.out.println("❌ Error deleting book: " + e.getMessage());
            return false;
        }
    }
    
    public static boolean update(String book_id, String new_title, String new_author_id,
                                 String new_genre, String new_status) {
        
        String sql = "UPDATE book SET book_title = ?, author_id = ?, genre = ?, status = ? "
                   + "WHERE book_id = ?";
        
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setString(1, new_title);
            pstmt.setString(2, new_author_id);
            pstmt.setString(3, new_genre);
            pstmt.setString(4, new_status);
            pstmt.setString(5, book_id);
            
            int rowsUpdated = pstmt.executeUpdate();
            return rowsUpdated > 0;
            
        } catch (SQLException e) {
            System.out.println("❌ Error updating book: " + e.getMessage());
            return false;
        }
    }
    
    
    public static boolean clearAll() {
        
        String sql = "DELETE FROM book";
        
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.executeUpdate();
            System.out.println("✅ Book table cleared.");
            return true;
            
        } catch (SQLException e) {
            System.out.println("❌ Error clearing book table: " + e.getMessage());
            return false;
        }
    }
    
}
