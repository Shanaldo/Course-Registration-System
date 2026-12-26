package db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import model.Admin;
import model.StudentUser;
import model.User;

// SQL for the users and password_resets tables.
public class UserDAO implements Repository<User, Integer> {

    // lock time is worked out by MySQL so the clocks always match
    private static final String SELECT_USER = """
            SELECT user_id, username, password_hash, role, email, admin_level, student_id,
                   must_change_password, failed_attempts,
                   GREATEST(COALESCE(TIMESTAMPDIFF(SECOND, NOW(), locked_until), 0), 0) AS lock_seconds
            FROM users
            """;

    public User findByUsername(Connection conn, String username) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(SELECT_USER + " WHERE username = ?")) {
            ps.setString(1, username);
            return single(ps);
        }
    }

    @Override
    public User findById(Connection conn, Integer userId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(SELECT_USER + " WHERE user_id = ?")) {
            ps.setInt(1, userId);
            return single(ps);
        }
    }

    @Override
    public List<User> findAll(Connection conn) throws SQLException {
        List<User> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(SELECT_USER + " ORDER BY role, username");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(map(rs));
            }
        }
        return list;
    }

    public List<Admin> listAdmins(Connection conn) throws SQLException {
        List<Admin> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                SELECT_USER + " WHERE role = 'ADMIN' ORDER BY admin_level DESC, username");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add((Admin) map(rs));
            }
        }
        return list;
    }

    public int countAdmins(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM users WHERE role = 'ADMIN'");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        }
    }

    // saves a new account and sets its generated ID
    @Override
    public void insert(Connection conn, User u) throws SQLException {
        String sql = """
                INSERT INTO users (username, password_hash, role, email, admin_level, student_id, must_change_password)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, u.getUsername());
            ps.setString(2, u.getPasswordHash());
            ps.setString(3, u.getRole().name());
            ps.setString(4, u.getEmail());
            // admins store a level, students store their student ID
            if (u instanceof Admin a) {
                ps.setInt(5, a.getLevel());
                ps.setNull(6, Types.CHAR);
            } else if (u instanceof StudentUser s) {
                ps.setNull(5, Types.TINYINT);
                ps.setString(6, s.getStudentId());
            }
            ps.setBoolean(7, u.isMustChangePassword());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                u.setId(keys.getInt(1));
            }
        }
    }

    // saves email, admin level and the must-change-password flag
    @Override
    public void update(Connection conn, User u) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE users SET email = ?, admin_level = ?, must_change_password = ? WHERE user_id = ?")) {
            ps.setString(1, u.getEmail());
            if (u instanceof Admin a) {
                ps.setInt(2, a.getLevel());
            } else {
                ps.setNull(2, Types.TINYINT);
            }
            ps.setBoolean(3, u.isMustChangePassword());
            ps.setInt(4, u.getId());
            ps.executeUpdate();
        }
    }

    public void updatePassword(Connection conn, int userId, String hash, boolean mustChange) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE users SET password_hash = ?, must_change_password = ? WHERE user_id = ?")) {
            ps.setString(1, hash);
            ps.setBoolean(2, mustChange);
            ps.setInt(3, userId);
            ps.executeUpdate();
        }
    }

    public void updateEmail(Connection conn, int userId, String email) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE users SET email = ? WHERE user_id = ?")) {
            ps.setString(1, email);
            ps.setInt(2, userId);
            ps.executeUpdate();
        }
    }

    public void updateEmailForStudent(Connection conn, String studentId, String email) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE users SET email = ? WHERE student_id = ?")) {
            ps.setString(1, email);
            ps.setString(2, studentId);
            ps.executeUpdate();
        }
    }

    public void updateAdminLevel(Connection conn, int userId, int level) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE users SET admin_level = ? WHERE user_id = ?")) {
            ps.setInt(1, level);
            ps.setInt(2, userId);
            ps.executeUpdate();
        }
    }

    @Override
    public void delete(Connection conn, Integer userId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM users WHERE user_id = ?")) {
            ps.setInt(1, userId);
            ps.executeUpdate();
        }
    }

    // login attempts / lockout

    public void setFailedAttempts(Connection conn, int userId, int attempts) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE users SET failed_attempts = ? WHERE user_id = ?")) {
            ps.setInt(1, attempts);
            ps.setInt(2, userId);
            ps.executeUpdate();
        }
    }

    public void lock(Connection conn, int userId, int minutes) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE users SET failed_attempts = 0, locked_until = NOW() + INTERVAL ? MINUTE WHERE user_id = ?")) {
            ps.setInt(1, minutes);
            ps.setInt(2, userId);
            ps.executeUpdate();
        }
    }

    public void clearLock(Connection conn, int userId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE users SET failed_attempts = 0, locked_until = NULL WHERE user_id = ?")) {
            ps.setInt(1, userId);
            ps.executeUpdate();
        }
    }

    // password reset codes

    public void createResetCode(Connection conn, int userId, String codeHash, int minutesValid) throws SQLException {
        // older codes stop working
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE password_resets SET used = TRUE WHERE user_id = ? AND used = FALSE")) {
            ps.setInt(1, userId);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO password_resets (user_id, code_hash, expires_at) VALUES (?, ?, NOW() + INTERVAL ? MINUTE)")) {
            ps.setInt(1, userId);
            ps.setString(2, codeHash);
            ps.setInt(3, minutesValid);
            ps.executeUpdate();
        }
    }

    // returns {reset_id, attempts, code_hash} of the latest valid code, or null
    public Object[] findActiveResetCode(Connection conn, int userId) throws SQLException {
        String sql = """
                SELECT reset_id, attempts, code_hash FROM password_resets
                WHERE user_id = ? AND used = FALSE AND expires_at > NOW()
                ORDER BY reset_id DESC LIMIT 1
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return new Object[]{rs.getInt(1), rs.getInt(2), rs.getString(3)};
            }
        }
    }

    public void incrementResetAttempts(Connection conn, int resetId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE password_resets SET attempts = attempts + 1 WHERE reset_id = ?")) {
            ps.setInt(1, resetId);
            ps.executeUpdate();
        }
    }

    public void markResetUsed(Connection conn, int resetId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE password_resets SET used = TRUE WHERE reset_id = ?")) {
            ps.setInt(1, resetId);
            ps.executeUpdate();
        }
    }

    // helpers

    private User single(PreparedStatement ps) throws SQLException {
        try (ResultSet rs = ps.executeQuery()) {
            return rs.next() ? map(rs) : null;
        }
    }

    // creates an Admin or StudentUser based on the role column
    private User map(ResultSet rs) throws SQLException {
        User u = switch (rs.getString("role")) {
            case "ADMIN" -> new Admin(rs.getInt("user_id"), rs.getString("username"),
                    rs.getString("password_hash"), rs.getString("email"), rs.getInt("admin_level"));
            default -> new StudentUser(rs.getInt("user_id"), rs.getString("password_hash"),
                    rs.getString("email"), rs.getString("student_id"));
        };
        u.setMustChangePassword(rs.getBoolean("must_change_password"));
        u.setFailedAttempts(rs.getInt("failed_attempts"));
        u.setLockSecondsRemaining(rs.getLong("lock_seconds"));
        return u;
    }
}
