import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

public class Author_dao {

    
    public static boolean add(String author_id, String first_name, 
                              String last_name, String nationality) {
        
        String sql = "INSERT INTO author (author_id, author_first_name, "
                   + "author_last_name, author_nationality) VALUES (?, ?, ?, ?)";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setString(1, author_id);
            pstmt.setString(2, first_name);
            pstmt.setString(3, last_name);
            pstmt.setString(4, nationality);
            
            int rowsInserted = pstmt.executeUpdate();
            return rowsInserted > 0;
            
        } catch (SQLException e) {
            System.out.println("Error adding author: " + e.getMessage());
            return false;
        }
    }

    
    public static boolean delete(String author_id) {
        
        String sql = "DELETE FROM author WHERE author_id = ?";
        
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setString(1, author_id);
            
            int rowsDeleted = pstmt.executeUpdate();
            return rowsDeleted > 0;
            
        } catch (SQLException e) {
            System.out.println("Error deleting author: " + e.getMessage());
            return false;
        }
    }

    
    public static boolean update(String author_id, String new_first_name,
                                 String new_last_name, String new_nationality) {
        
        String sql = "UPDATE author SET author_first_name = ?, "
                   + "author_last_name = ?, author_nationality = ? "
                   + "WHERE author_id = ?";
        
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setString(1, new_first_name);
            pstmt.setString(2, new_last_name);
            pstmt.setString(3, new_nationality);
            pstmt.setString(4, author_id);
            
            int rowsUpdated = pstmt.executeUpdate();
            return rowsUpdated > 0;
            
        } catch (SQLException e) {
            System.out.println("Error updating author: " + e.getMessage());
            return false;
        }
    }

    
    public static boolean clearAll() {
        
        String sql = "DELETE FROM author";
        
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.executeUpdate();
            System.out.println("Author table cleared.");
            return true;
            
        } catch (SQLException e) {
            System.out.println("Error clearing author table: " + e.getMessage());
            return false;
        }
    }
    
    }

