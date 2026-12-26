package app;

import model.Admin;
import model.StudentUser;
import model.User;
import service.AuthService;
import service.PasswordResetService;
import service.ServiceException;
import util.Config;
import util.SecurityUtil;

// Main menu: login and forgot password
class MainMenu extends Menu {
    private final AuthService auth = new AuthService();
    private final PasswordResetService resets = new PasswordResetService();

    MainMenu() {
        option("Admin Menu", () -> login(true));
        option("Student Menu", () -> login(false));
        option("Forgot Password", this::forgotPassword);
    }

    @Override
    protected String title() {
        return "Welcome to the Course Registration System";
    }

    @Override
    protected String exitLabel() {
        return "Exit";
    }

    private void login(boolean wantAdmin) {
        if (!wantAdmin) {
            ConsoleIO.say("Students: your username is your 7-digit student ID.");
        }
        String username = ConsoleIO.line("Enter username: ");
        String password = ConsoleIO.password("Enter password: ");

        User user;
        try {
            user = auth.login(username, password);
        } catch (ServiceException e) {
            ConsoleIO.problem(e.getMessage());
            return;
        }
        if ((user instanceof Admin) != wantAdmin) {
            ConsoleIO.problem(wantAdmin ? "That is not an admin account." : "That is not a student account.");
            return;
        }
        ConsoleIO.say("Login successful! Welcome, " + user.describe() + ".");

        if (user.isMustChangePassword()) {
            forceNewPassword(user, password);
        }

        // the type of user decides which menu opens
        Menu home = switch (user) {
            case Admin admin -> new AdminMenu(admin);
            case StudentUser student -> new StudentMenu(student);
        };
        home.run();
    }

    // first login: student must change the default password
    private void forceNewPassword(User user, String currentPassword) {
        ConsoleIO.say("WARNING: This is your first login.\n"
                + "For security reasons, you must change your default password.\n"
                + "(Type \"cancel\" to log out instead; you'll be asked again next time.)\n"
                + "Password rules: " + SecurityUtil.PASSWORD_RULES);
        ConsoleIO.gap();
        boolean changed = false;
        while (!changed) {
            String newPassword = ConsoleIO.password("Please enter a new password: ");
            String confirm = ConsoleIO.password("Re-enter the new password: ");
            changed = ConsoleIO.attempt(() -> auth.changePassword(user.getId(), currentPassword, newPassword, confirm));
        }
        user.setMustChangePassword(false);
        ConsoleIO.say("Your password has been updated. Please use the new password next time.");
    }

    private void forgotPassword() {
        ConsoleIO.heading("Forgot Password");
        ConsoleIO.say("Students: your username is your student ID.");
        ConsoleIO.gap();
        String username = ConsoleIO.line("Enter your username: ");
        String email = ConsoleIO.line("Enter your registered email: ");
        resets.requestCode(username, email);
        ConsoleIO.say((Config.getBoolean("mail.enabled", false)
                ? "A verification code has been sent to your email."
                : "Email is in test mode: the code was printed above.")
                + "\nThe code expires in " + PasswordResetService.CODE_MINUTES + " minutes.");
        ConsoleIO.gap();

        String code = ConsoleIO.line("Enter the verification code: ");
        ConsoleIO.say("Password rules: " + SecurityUtil.PASSWORD_RULES);
        ConsoleIO.gap();
        String newPassword = ConsoleIO.password("Enter your new password: ");
        String confirm = ConsoleIO.password("Re-enter your new password: ");
        resets.resetPassword(username, code, newPassword, confirm);
        ConsoleIO.say("Password successfully reset!");
    }
}
