package service;

import db.Database;
import db.NotificationDAO;
import java.util.List;
import model.Notification;

// Notifications shown to students at login
public class NotificationService {
    private final NotificationDAO notifications = new NotificationDAO();

    // returns unseen notifications and marks them as seen
    public List<Notification> collectNew(String studentId) {
        return Database.transaction(conn -> {
            List<Notification> unseen = notifications.unseen(conn, studentId);
            notifications.markAllSeen(conn, studentId);
            return unseen;
        });
    }

    public List<Notification> recent(String studentId) {
        return Database.query(conn -> notifications.recent(conn, studentId, 10));
    }
}
