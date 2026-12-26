package db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import model.Student;

// SQL for the students table.
public class StudentDAO implements Repository<Student, String> {

    @Override
    public void insert(Connection conn, Student s) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO students (student_id, name, email) VALUES (?, ?, ?)")) {
            ps.setString(1, s.getId());
            ps.setString(2, s.getName());
            ps.setString(3, s.getEmail());
            ps.executeUpdate();
        }
    }

    @Override
    public void update(Connection conn, Student s) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE students SET name = ?, email = ? WHERE student_id = ?")) {
            ps.setString(1, s.getName());
            ps.setString(2, s.getEmail());
            ps.setString(3, s.getId());
            ps.executeUpdate();
        }
    }

    // their login and enrollments are deleted too (ON DELETE CASCADE)
    @Override
    public void delete(Connection conn, String studentId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM students WHERE student_id = ?")) {
            ps.setString(1, studentId);
            ps.executeUpdate();
        }
    }

    @Override
    public Student findById(Connection conn, String studentId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT student_id, name, email FROM students WHERE student_id = ?")) {
            ps.setString(1, studentId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    @Override
    public List<Student> findAll(Connection conn) throws SQLException {
        return search(conn, "");
    }

    public int count(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM students");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        }
    }

    // true if another student already uses this email
    public boolean emailTaken(Connection conn, String email, String excludeId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT 1 FROM students WHERE LOWER(email) = LOWER(?) AND student_id <> ?")) {
            ps.setString(1, email);
            ps.setString(2, excludeId == null ? "" : excludeId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    // students whose ID, name or email contains the text
    public List<Student> search(Connection conn, String text) throws SQLException {
        String like = "%" + (text == null ? "" : text.trim()) + "%";
        List<Student> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("""
                SELECT student_id, name, email FROM students
                WHERE student_id LIKE ? OR name LIKE ? OR email LIKE ?
                ORDER BY name
                """)) {
            ps.setString(1, like);
            ps.setString(2, like);
            ps.setString(3, like);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(map(rs));
                }
            }
        }
        return list;
    }

    private Student map(ResultSet rs) throws SQLException {
        return new Student(rs.getString("student_id"), rs.getString("name"), rs.getString("email"));
    }
}
