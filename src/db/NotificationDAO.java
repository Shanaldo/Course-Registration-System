package db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import model.Notification;

// SQL for the notifications table.
public class NotificationDAO {

    public void add(Connection conn, String studentId, String message) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO notifications (student_id, message) VALUES (?, ?)")) {
            ps.setString(1, studentId);
            ps.setString(2, message);
            ps.executeUpdate();
        }
    }

    // unseen notifications, oldest first
    public List<Notification> unseen(Connection conn, String studentId) throws SQLException {
        return list(conn, "WHERE student_id = ? AND seen = FALSE ORDER BY created_at, notification_id", studentId);
    }

    // latest notifications, newest first
    public List<Notification> recent(Connection conn, String studentId, int limit) throws SQLException {
        return list(conn, "WHERE student_id = ? ORDER BY created_at DESC, notification_id DESC LIMIT " + limit,
                studentId);
    }

    public void markAllSeen(Connection conn, String studentId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE notifications SET seen = TRUE WHERE student_id = ? AND seen = FALSE")) {
            ps.setString(1, studentId);
            ps.executeUpdate();
        }
    }

    private List<Notification> list(Connection conn, String where, String studentId) throws SQLException {
        List<Notification> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT notification_id, student_id, message, created_at, seen FROM notifications " + where)) {
            ps.setString(1, studentId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Timestamp ts = rs.getTimestamp("created_at");
                    list.add(new Notification(rs.getInt("notification_id"), rs.getString("student_id"),
                            rs.getString("message"), ts == null ? null : ts.toLocalDateTime(),
                            rs.getBoolean("seen")));
                }
            }
        }
        return list;
    }
}
