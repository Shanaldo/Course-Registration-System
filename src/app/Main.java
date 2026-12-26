// Author: Shanaldo Carty
// Course Registration System

package app;

import db.DatabaseSetup;
import service.AuthService;
import service.ServiceException;
import util.SecurityUtil;

// Starts the program
public class Main {
    private static final AuthService auth = new AuthService();

    public static void main(String[] args) {
        ConsoleIO.install();
        // set up the database before anything else
        try {
            DatabaseSetup.run();
        } catch (ServiceException e) {
            ConsoleIO.problem("Error: " + e.getMessage());
            return;
        }

        if (auth.needsSetup()) {
            try {
                firstTimeSetup();
            } catch (CancelledException e) {
                ConsoleIO.say("Setup cancelled. The program needs a Master Admin account to run. Goodbye!");
                return;
            }
        }

        new MainMenu().run();
        ConsoleIO.say("Goodbye!");
    }

    // first run: create the Master Admin
    private static void firstTimeSetup() {
        ConsoleIO.heading("First-time setup");
        ConsoleIO.say("No admin accounts exist yet. Create the Master Admin account.\n"
                + "(Type \"cancel\" at any prompt to quit.)\n"
                + "Password rules: " + SecurityUtil.PASSWORD_RULES);
        ConsoleIO.gap();
        boolean done = false;
        while (!done) {
            String username = ConsoleIO.line("Username (no spaces): ");
            String email = ConsoleIO.line("Email: ");
            String password = ConsoleIO.password("Password: ");
            String confirm = ConsoleIO.password("Confirm password: ");
            done = ConsoleIO.attempt(() -> auth.createFirstAdmin(username, email, password, confirm));
        }
        ConsoleIO.say("Master Admin created. You can now log in from the Admin Menu.");
    }
}
