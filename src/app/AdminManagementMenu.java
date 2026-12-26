package app;

import java.util.List;
import model.Admin;
import util.SecurityUtil;

// Admin menu section: admin accounts
class AdminManagementMenu extends AdminSection {

    AdminManagementMenu(Admin admin) {
        super(admin);
        option("Add Admin", this::addAdmin, this::needMasterAdmin);
        option("Remove Admin", this::removeAdmin, this::needMasterAdmin);
        option("Modify Admin", this::modifyAdmin, this::needMasterAdmin);
        option("Display All Admins", this::displayAdmins, this::needAdminViewer);
        option("View Admin Details", this::viewAdmin, this::needAdminViewer);
    }

    @Override
    protected String title() {
        return "Admin Management";
    }

    private void addAdmin() {
        String username = ConsoleIO.line("Enter admin username (no spaces): ");
        String email = ConsoleIO.line("Enter admin email: ");
        ConsoleIO.say("Password rules: " + SecurityUtil.PASSWORD_RULES);
        ConsoleIO.gap();
        String password = ConsoleIO.password("Enter admin password: ");
        String confirm = ConsoleIO.password("Confirm password: ");
        int level = ConsoleIO.integer("Enter admin level (1 = Admin, 2 = Senior Admin, 3 = Master Admin): ");
        admins.addAdmin(admin, username, email, password, confirm, level);
        ConsoleIO.say("Admin added successfully with level: " + Admin.levelName(level));
    }

    private void removeAdmin() {
        Admin target = findAdmin(ConsoleIO.line("Enter admin username to remove: "));
        if (target != null && ConsoleIO.yes("Remove admin " + target.getUsername() + "?")) {
            admins.removeAdmin(admin, target.getId());
            ConsoleIO.say("Admin removed successfully.");
        }
    }

    private void modifyAdmin() {
        Admin target = findAdmin(ConsoleIO.line("Enter admin username to modify: "));
        if (target == null) {
            return;
        }
        String email = ConsoleIO.line("New email [" + target.getEmail() + "] (Enter to keep): ");
        int level = ConsoleIO.integer("New admin level (1 = Admin, 2 = Senior Admin): ");
        admins.updateAdmin(admin, target.getId(), email.isEmpty() ? target.getEmail() : email, level);
        ConsoleIO.say("Admin details updated.");
    }

    private void displayAdmins() {
        ConsoleIO.heading("Admin Users");
        List<String[]> rows = ConsoleIO.rows();
        for (Admin a : admins.listAdmins(admin)) {
            rows.add(new String[]{a.getUsername(), a.getEmail(), a.getLevelName()});
        }
        ConsoleIO.table(new String[]{"Username", "Email", "Level"}, rows);
    }

    private void viewAdmin() {
        Admin a = findAdmin(ConsoleIO.line("Enter admin username to view: "));
        if (a != null) {
            ConsoleIO.gap();
            System.out.println("  Username: " + a.getUsername());
            System.out.println("  Email:    " + a.getEmail());
            System.out.println("  Level:    " + a.getLevelName());
        }
    }

    private Admin findAdmin(String username) {
        for (Admin a : admins.listAdmins(admin)) {
            if (a.getUsername().equalsIgnoreCase(username.trim())) {
                return a;
            }
        }
        ConsoleIO.problem("No admin account found with username " + username + ".");
        return null;
    }
}
