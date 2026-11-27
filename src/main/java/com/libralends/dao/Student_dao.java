import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

public class Student_dao {

    
    public static boolean add(String student_id, String first_name, String last_name,
                              String date_of_birth, String course, String contact_no,
                              String clearance_status) {
        
        String sql = "INSERT INTO student (student_id, first_name, last_name, date_of_birth, "
                   + "course, contact_no, clearance_status) VALUES (?, ?, ?, ?, ?, ?, ?)";
        
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setString(1, student_id);
            pstmt.setString(2, first_name);
            pstmt.setString(3, last_name);
            pstmt.setString(4, date_of_birth);
            pstmt.setString(5, course);
            pstmt.setString(6, contact_no);
            pstmt.setString(7, clearance_status);
            
            int rowsInserted = pstmt.executeUpdate();
            return rowsInserted > 0;
            
        } catch (SQLException e) {
            System.out.println("❌ Error adding student: " + e.getMessage());
            return false;
        }
    }
    
    public static boolean delete(String student_id) {
        
        String sql = "DELETE FROM student WHERE student_id = ?";
        
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setString(1, student_id);
            
            int rowsDeleted = pstmt.executeUpdate();
            return rowsDeleted > 0;
            
        } catch (SQLException e) {
            System.out.println("❌ Error deleting student: " + e.getMessage());
            return false;
        }
    }
    
    public static boolean update(String student_id, String new_first_name, String new_last_name,
                                  String new_dob, String new_course, String new_contact,
                                  String new_clearance) {
        
        String sql = "UPDATE student SET first_name = ?, last_name = ?, date_of_birth = ?, "
                   + "course = ?, contact_no = ?, clearance_status = ? WHERE student_id = ?";
        
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setString(1, new_first_name);
            pstmt.setString(2, new_last_name);
            pstmt.setString(3, new_dob);
            pstmt.setString(4, new_course);
            pstmt.setString(5, new_contact);
            pstmt.setString(6, new_clearance);
            pstmt.setString(7, student_id);
            
            int rowsUpdated = pstmt.executeUpdate();
            return rowsUpdated > 0;
            
        } catch (SQLException e) {
            System.out.println("❌ Error updating student: " + e.getMessage());
            return false;
        }
    }
    
    public static boolean clearAll() {
        
        String sql = "DELETE FROM student";
        
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.executeUpdate();
            System.out.println("✅ Student table cleared.");
            return true;
            
        } catch (SQLException e) {
            System.out.println("❌ Error clearing student table: " + e.getMessage());
            return false;
        }
    }
}
