package db;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import model.Course;
import model.Enrollment;
import model.EnrollmentStatus;
import model.GradingComponent;

// SQL for the archive tables (removed courses and their history)
public class ArchiveDAO {

    // One archived course, for listing.
    public record ArchivedCourse(int archiveId, String courseId, String name, int credits,
                                 String prerequisites, String grading, String archivedAt,
                                 String archivedBy, int records) { }

    // Copies the course and all its enrollment rows into the archive tables.
    public int archiveCourse(Connection conn, Course c, String archivedBy) throws SQLException {
        List<String> parts = new ArrayList<>();
        for (GradingComponent gc : c.getComponents()) {
            parts.add(gc.toString());
        }

        int archiveId;
        try (PreparedStatement ps = conn.prepareStatement("""
                INSERT INTO archived_courses (course_id, name, credits, capacity, prerequisites, grading, archived_by)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, c.getId());
            ps.setString(2, c.getName());
            ps.setInt(3, c.getCredits());
            ps.setInt(4, c.getCapacity());
            ps.setString(5, c.getPrerequisitesText());
            ps.setString(6, String.join(", ", parts));
            ps.setString(7, archivedBy);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                archiveId = keys.getInt(1);
            }
        }

        // copy every enrollment row for this course
        try (PreparedStatement ps = conn.prepareStatement("""
                INSERT INTO archived_enrollments
                    (archive_id, student_id, course_id, course_name, credits, status,
                     requested_at, final_percentage, letter_grade, updated_at)
                SELECT ?, e.student_id, e.course_id, ?, ?, e.status,
                       e.requested_at, e.final_percentage, e.letter_grade, e.updated_at
                FROM enrollments e
                WHERE e.course_id = ?
                """)) {
            ps.setInt(1, archiveId);
            ps.setString(2, c.getName());
            ps.setInt(3, c.getCredits());
            ps.setString(4, c.getId());
            return ps.executeUpdate();
        }
    }

    public List<ArchivedCourse> listArchives(Connection conn) throws SQLException {
        List<ArchivedCourse> list = new ArrayList<>();
        String sql = """
                SELECT a.archive_id, a.course_id, a.name, a.credits, a.prerequisites, a.grading,
                       DATE_FORMAT(a.archived_at, '%Y-%m-%d %H:%i') AS archived_at, a.archived_by,
                       (SELECT COUNT(*) FROM archived_enrollments ae WHERE ae.archive_id = a.archive_id) AS records
                FROM archived_courses a
                ORDER BY a.archived_at DESC, a.archive_id DESC
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(new ArchivedCourse(rs.getInt("archive_id"), rs.getString("course_id"),
                        rs.getString("name"), rs.getInt("credits"), rs.getString("prerequisites"),
                        rs.getString("grading"), rs.getString("archived_at"), rs.getString("archived_by"),
                        rs.getInt("records")));
            }
        }
        return list;
    }

    // All records in one archived course.
    public List<Enrollment> recordsForArchive(Connection conn, int archiveId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(SELECT + " WHERE ae.archive_id = ? ORDER BY s.name")) {
            ps.setInt(1, archiveId);
            return list(ps);
        }
    }

    // All archived records for one student, newest first.
    public List<Enrollment> recordsForStudent(Connection conn, String studentId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                SELECT + " WHERE ae.student_id = ? ORDER BY ae.requested_at DESC, ae.archived_enrollment_id DESC")) {
            ps.setString(1, studentId);
            return list(ps);
        }
    }

    private static final String SELECT = """
            SELECT ae.archived_enrollment_id, ae.student_id, s.name AS student_name, s.email AS student_email, ae.course_id,
                   ae.course_name, ae.credits, ae.status, ae.requested_at, ae.final_percentage, ae.letter_grade
            FROM archived_enrollments ae
            JOIN students s ON s.student_id = ae.student_id
            """;

    private List<Enrollment> list(PreparedStatement ps) throws SQLException {
        List<Enrollment> list = new ArrayList<>();
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Enrollment e = new Enrollment();
                e.setId(rs.getInt("archived_enrollment_id"));
                e.setArchived(true);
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
