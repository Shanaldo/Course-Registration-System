package service;

import db.Database;
import db.UserDAO;
import model.Admin;
import model.StudentUser;
import model.User;
import util.SecurityUtil;
import util.Validators;

// Login, lockout and password changes
public class AuthService {
    public static final int MAX_ATTEMPTS = 5;
    public static final int LOCK_MINUTES = 30;

    private final UserDAO users = new UserDAO();

    // true on the first run (no admins yet)
    public boolean needsSetup() {
        return Database.query(conn -> users.countAdmins(conn) == 0);
    }

    // creates the first Master Admin
    public void createFirstAdmin(String username, String email, String password, String confirm) {
        username = username.trim();
        email = email.trim();
        if (!Validators.isAdminUsername(username)) {
            throw new ServiceException("Username must be 3-30 characters, start with a letter and have no spaces.");
        }
        checkNewPassword(password, confirm);

        Admin admin = new Admin(0, username, SecurityUtil.hashPassword(password), email, Admin.LEVEL_MASTER);
        Database.execute(conn -> {
            if (users.countAdmins(conn) > 0) {
                throw new ServiceException("An admin already exists.");
            }
            users.insert(conn, admin);
        });
    }

    // checks the login; locks the account after 5 failed tries
    public User login(String username, String password) {
        String name = username == null ? "" : username.trim();
        if (name.isEmpty() || password == null || password.isEmpty()) {
            throw new ServiceException("Please enter your username and password.");
        }

        return Database.transaction(conn -> {
            User user = users.findByUsername(conn, name);
            if (user == null) {
                throw new ServiceException("Invalid username or password.");
            }
            if (user.isLocked()) {
                long minutes = (user.getLockSecondsRemaining() + 59) / 60;
                throw new ServiceException("Too many failed attempts. This account is locked for another "
                        + minutes + " minute(s).");
            }
            if (!SecurityUtil.verifyPassword(password, user.getPasswordHash())) {
                int attempts = user.getFailedAttempts() + 1;
                if (attempts >= MAX_ATTEMPTS) {
                    users.lock(conn, user.getId(), LOCK_MINUTES);
                    // save the lock before reporting the error
                    conn.commit();
                    throw new ServiceException("Too many failed attempts. This account is locked for "
                            + LOCK_MINUTES + " minutes.");
                }
                users.setFailedAttempts(conn, user.getId(), attempts);
                conn.commit();
                throw new ServiceException("Invalid username or password. Attempts left: "
                        + (MAX_ATTEMPTS - attempts));
            }
            users.clearLock(conn, user.getId());
            return user;
        });
    }

    // changes a password after checking the current one
    public void changePassword(int userId, String currentPassword, String newPassword, String confirm) {
        checkNewPassword(newPassword, confirm);
        if (newPassword.equals(currentPassword)) {
            throw new ServiceException("The new password must be different from the current one.");
        }
        Database.execute(conn -> {
            User user = users.findById(conn, userId);
            if (user == null) {
                throw new ServiceException("Account not found.");
            }
            if (!SecurityUtil.verifyPassword(currentPassword, user.getPasswordHash())) {
                throw new ServiceException("Your current password is incorrect.");
            }
            if (user instanceof StudentUser su && newPassword.equals(su.getStudentId())) {
                throw new ServiceException("Your password can't be your student ID.");
            }
            users.updatePassword(conn, userId, SecurityUtil.hashPassword(newPassword), false);
        });
    }

    // rules for any new password
    static void checkNewPassword(String password, String confirm) {
        if (!SecurityUtil.isStrongPassword(password)) {
            throw new ServiceException("Password is too weak.\n" + SecurityUtil.PASSWORD_RULES);
        }
        if (!password.equals(confirm)) {
            throw new ServiceException("The two passwords don't match.");
        }
    }
}
