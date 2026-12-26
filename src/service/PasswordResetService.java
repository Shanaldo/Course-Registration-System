package service;

import db.Database;
import db.UserDAO;
import model.StudentUser;
import model.User;
import util.EmailUtil;
import util.SecurityUtil;

// Forgot password: email a 6-digit code, then reset with it
public class PasswordResetService {
    public static final int CODE_MINUTES = 10;
    public static final int MAX_CODE_ATTEMPTS = 5;

    private final UserDAO users = new UserDAO();

    // step 1: check username and email, then send a code
    public void requestCode(String username, String email) {
        String name = username.trim();
        String mail = email.trim();
        String code = SecurityUtil.randomCode();

        User user = Database.transaction(conn -> {
            User u = users.findByUsername(conn, name);
            if (u == null || !u.getEmail().equalsIgnoreCase(mail)) {
                throw new ServiceException("No account matches that username and email.");
            }
            users.createResetCode(conn, u.getId(), SecurityUtil.hashPassword(code), CODE_MINUTES);
            return u;
        });

        EmailUtil.send(user.getEmail(), "Reset Your Password",
                "Dear " + user.getUsername() + ",\n\n"
                        + "We received a request to reset your password for the Course Registration System.\n"
                        + "Your verification code is: " + code + "\n\n"
                        + "It expires in " + CODE_MINUTES + " minutes.\n"
                        + "If you did not ask for this, you can ignore this email.\n\n"
                        + "Course Registration Support Team");
    }

    // step 2: check the code and save the new password
    public void resetPassword(String username, String code, String newPassword, String confirm) {
        AuthService.checkNewPassword(newPassword, confirm);
        String name = username.trim();
        String enteredCode = code.trim();

        Database.execute(conn -> {
            User user = users.findByUsername(conn, name);
            Object[] reset = (user == null) ? null : users.findActiveResetCode(conn, user.getId());
            if (reset == null) {
                throw new ServiceException("This code has expired or was never sent. Please request a new one.");
            }
            int resetId = (Integer) reset[0];
            int attempts = (Integer) reset[1];
            String codeHash = (String) reset[2];

            if (attempts >= MAX_CODE_ATTEMPTS) {
                users.markResetUsed(conn, resetId);
                conn.commit();
                throw new ServiceException("Too many wrong codes. Please request a new one.");
            }
            if (!SecurityUtil.verifyPassword(enteredCode, codeHash)) {
                users.incrementResetAttempts(conn, resetId);
                conn.commit();
                throw new ServiceException("That code is not correct.");
            }
            if (user instanceof StudentUser su && newPassword.equals(su.getStudentId())) {
                throw new ServiceException("Your password can't be your student ID.");
            }
            users.updatePassword(conn, user.getId(), SecurityUtil.hashPassword(newPassword), false);
            users.markResetUsed(conn, resetId);
            users.clearLock(conn, user.getId()); // also unlocks the account
        });
    }
}
