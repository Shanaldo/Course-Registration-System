package db;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import model.Enrollment;
import model.EnrollmentStatus;

// SQL for the enrollments table (one row per registration)
public class EnrollmentDAO {

    private static final String SELECT = """
            SELECT e.enrollment_id, e.student_id, s.name AS student_name, s.email AS student_email, e.course_id,
                   c.name AS course_name, c.credits, e.status, e.requested_at,
                   e.final_percentage, e.letter_grade
            FROM enrollments e
            JOIN students s ON s.student_id = e.student_id
            JOIN courses c  ON c.course_id  = e.course_id
            """;

    private static final String ACTIVE = "e.status IN ('ENROLLED','PRIORITY','WAITLISTED')";
    private static final String QUEUE_ORDER = " ORDER BY e.requested_at, e.enrollment_id";

    public int insert(Connection conn, String studentId, String courseId, EnrollmentStatus status) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO enrollments (student_id, course_id, status) VALUES (?, ?, ?)",
                PreparedStatement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, studentId);
            ps.setString(2, courseId);
            ps.setString(3, status.name());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getInt(1);
            }
        }
    }

    public void updateStatus(Connection conn, int enrollmentId, EnrollmentStatus status) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE enrollments SET status = ? WHERE enrollment_id = ?")) {
            ps.setString(1, status.name());
            ps.setInt(2, enrollmentId);
            ps.executeUpdate();
        }
    }

    public void setGrade(Connection conn, int enrollmentId, EnrollmentStatus status,
                         double percentage, String letter) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE enrollments SET status = ?, final_percentage = ?, letter_grade = ? WHERE enrollment_id = ?")) {
            ps.setString(1, status.name());
            ps.setBigDecimal(2, BigDecimal.valueOf(percentage));
            ps.setString(3, letter);
            ps.setInt(4, enrollmentId);
            ps.executeUpdate();
        }
    }

    public void delete(Connection conn, int enrollmentId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM enrollments WHERE enrollment_id = ?")) {
            ps.setInt(1, enrollmentId);
            ps.executeUpdate();
        }
    }

    public Enrollment findById(Connection conn, int enrollmentId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(SELECT + " WHERE e.enrollment_id = ?")) {
            ps.setInt(1, enrollmentId);
            return single(ps);
        }
    }

    // the student's current registration for a course, or null
    public Enrollment findActive(Connection conn, String studentId, String courseId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                SELECT + " WHERE e.student_id = ? AND e.course_id = ? AND " + ACTIVE)) {
            ps.setString(1, studentId);
            ps.setString(2, courseId);
            return single(ps);
        }
    }

    // the student's latest active registration
    public Enrollment findLatestActive(Connection conn, String studentId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                SELECT + " WHERE e.student_id = ? AND " + ACTIVE
                        + " ORDER BY e.requested_at DESC, e.enrollment_id DESC LIMIT 1")) {
            ps.setString(1, studentId);
            return single(ps);
        }
    }

    // active registrations, oldest first (for the undo stack)
    public List<Enrollment> listActiveOldestFirst(Connection conn, String studentId) throws SQLException {
        String where = studentId == null ? "" : " AND e.student_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(SELECT + " WHERE " + ACTIVE + where + QUEUE_ORDER)) {
            if (studentId != null) {
                ps.setString(1, studentId);
            }
            return list(ps);
        }
    }

    // credits earned from passed courses (archived ones included)
    public int creditsEarned(Connection conn, String studentId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
                SELECT COALESCE((SELECT SUM(c.credits) FROM enrollments e
                                 JOIN courses c ON c.course_id = e.course_id
                                 WHERE e.student_id = ? AND e.status = 'COMPLETED'), 0)
                     + COALESCE((SELECT SUM(ae.credits) FROM archived_enrollments ae
                                 WHERE ae.student_id = ? AND ae.status = 'COMPLETED'), 0)
                """)) {
            ps.setString(1, studentId);
            ps.setString(2, studentId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    // latest active registration by anyone
    public Enrollment findLatestActiveOverall(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                SELECT + " WHERE " + ACTIVE + " ORDER BY e.requested_at DESC, e.enrollment_id DESC LIMIT 1")) {
            return single(ps);
        }
    }

    // courses the student has passed (archived ones included)
    public Set<String> completedCourseIds(Connection conn, String studentId) throws SQLException {
        Set<String> ids = new HashSet<>();
        try (PreparedStatement ps = conn.prepareStatement("""
                SELECT course_id FROM enrollments WHERE student_id = ? AND status = 'COMPLETED'
                UNION
                SELECT course_id FROM archived_enrollments WHERE student_id = ? AND status = 'COMPLETED'
                """)) {
            ps.setString(1, studentId);
            ps.setString(2, studentId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ids.add(rs.getString(1));
                }
            }
        }
        return ids;
    }

    public int count(Connection conn, String courseId, EnrollmentStatus status) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT COUNT(*) FROM enrollments WHERE course_id = ? AND status = ?")) {
            ps.setString(1, courseId);
            ps.setString(2, status.name());
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    // counts rows with any of the given statuses
    public int countAll(Connection conn, EnrollmentStatus... statuses) throws SQLException {
        StringBuilder in = new StringBuilder();
        for (int i = 0; i < statuses.length; i++) {
            in.append(i == 0 ? "?" : ",?");
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT COUNT(*) FROM enrollments WHERE status IN (" + in + ")")) {
            for (int i = 0; i < statuses.length; i++) {
                ps.setString(i + 1, statuses[i].name());
            }
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    public int countActive(Connection conn, String courseId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT COUNT(*) FROM enrollments e WHERE e.course_id = ? AND " + ACTIVE)) {
            ps.setString(1, courseId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    public int countGraded(Connection conn, String courseId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT COUNT(*) FROM enrollments WHERE course_id = ? AND status IN ('COMPLETED','FAILED','DROPPED')")) {
            ps.setString(1, courseId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    // students in a course with a status, in queue order
    public List<Enrollment> listByCourse(Connection conn, String courseId, EnrollmentStatus status) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                SELECT + " WHERE e.course_id = ? AND e.status = ?" + QUEUE_ORDER)) {
            ps.setString(1, courseId);
            ps.setString(2, status.name());
            return list(ps);
        }
    }

    // completed or failed records for a course
    public List<Enrollment> listGradedByCourse(Connection conn, String courseId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                SELECT + " WHERE e.course_id = ? AND e.status IN ('COMPLETED','FAILED') ORDER BY s.name")) {
            ps.setString(1, courseId);
            return list(ps);
        }
    }

    // everything a student has registered for, newest first
    public List<Enrollment> listByStudent(Connection conn, String studentId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                SELECT + " WHERE e.student_id = ? ORDER BY e.requested_at DESC, e.enrollment_id DESC")) {
            ps.setString(1, studentId);
            return list(ps);
        }
    }

    // courses where the student holds a seat
    public List<String> enrolledCourseIds(Connection conn, String studentId) throws SQLException {
        List<String> ids = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT course_id FROM enrollments WHERE student_id = ? AND status = 'ENROLLED'")) {
            ps.setString(1, studentId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ids.add(rs.getString(1));
                }
            }
        }
        return ids;
    }

    // helpers

    private Enrollment single(PreparedStatement ps) throws SQLException {
        List<Enrollment> list = list(ps);
        return list.isEmpty() ? null : list.get(0);
    }

    private List<Enrollment> list(PreparedStatement ps) throws SQLException {
        List<Enrollment> list = new ArrayList<>();
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Enrollment e = new Enrollment();
                e.setId(rs.getInt("enrollment_id"));
                e.setStudentId(rs.getString("student_id"));
                e.setStudentName(rs.getString("student_name"));
                e.setStudentEmail(rs.getString("student_email"));
                e.setCourseId(rs.getString("course_id"));
                e.setCourseName(rs.getString("course_name"));
                e.setCredits(rs.getInt("credits"));
                e.setStatus(EnrollmentStatus.valueOf(rs.getString("status")));
                Timestamp ts = rs.getTimestamp("requested_at");
                e.setRequestedAt(ts == null ? null : ts.toLocalDateTime());
                BigDecimal pct = rs.getBigDecimal("final_percentage");
                e.setFinalPercentage(pct == null ? null : pct.doubleValue());
                e.setLetterGrade(rs.getString("letter_grade"));
                list.add(e);
            }
        }
        return list;
    }
}
