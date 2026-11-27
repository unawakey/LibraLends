import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

public class Borrower_dao {

    public static boolean add(int borrow_id, String student_id, String book_id,
                              String borrow_date, String date_returned, String due_date,
                              String return_book_condition, String librarian_notes) {
        
        String sql = "INSERT INTO borrower (borrow_id, student_id, book_id, borrow_date, "
                   + "date_returned, due_date, return_book_condition, librarian_notes) "
                   + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setInt(1, borrow_id);
            pstmt.setString(2, student_id);
            pstmt.setString(3, book_id);
            pstmt.setString(4, borrow_date);
            pstmt.setString(5, date_returned);
            pstmt.setString(6, due_date);
            pstmt.setString(7, return_book_condition);
            pstmt.setString(8, librarian_notes);
            
            int rowsInserted = pstmt.executeUpdate();
            return rowsInserted > 0;
            
        } catch (SQLException e) {
            System.out.println("Error adding borrow record: " + e.getMessage());
            return false;
        }
    }

    public static boolean delete(int borrow_id) {
        
        String sql = "DELETE FROM borrower WHERE borrow_id = ?";
        
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setInt(1, borrow_id);  // INT — not String
            
            int rowsDeleted = pstmt.executeUpdate();
            return rowsDeleted > 0;
            
        } catch (SQLException e) {
            System.out.println("Error deleting borrow record: " + e.getMessage());
            return false;
        }
    }

    public static boolean update(int borrow_id, String student_id, String book_id,
                                 String borrow_date, String date_returned, String due_date,
                                 String return_book_condition, String librarian_notes) {
        
        String sql = "UPDATE borrower SET student_id = ?, book_id = ?, borrow_date = ?, "
                   + "date_returned = ?, due_date = ?, return_book_condition = ?, "
                   + "librarian_notes = ? WHERE borrow_id = ?";
        
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setString(1, student_id);
            pstmt.setString(2, book_id);
            pstmt.setString(3, borrow_date);
            pstmt.setString(4, date_returned);
            pstmt.setString(5, due_date);
            pstmt.setString(6, return_book_condition);
            pstmt.setString(7, librarian_notes);
            pstmt.setInt(8, borrow_id);
            
            int rowsUpdated = pstmt.executeUpdate();
            return rowsUpdated > 0;
            
        } catch (SQLException e) {
            System.out.println("Error updating borrow record: " + e.getMessage());
            return false;
        }
    }

    public static boolean clearAll() {
        
        String sql = "DELETE FROM borrower";
        
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.executeUpdate();
            System.out.println("Borrower table cleared.");
            return true;
            
        } catch (SQLException e) {
            System.out.println("Error clearing borrower table: " + e.getMessage());
            return false;
        }
    }
    
}

