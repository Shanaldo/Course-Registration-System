package app;

import model.Admin;

// Admin home menu
class AdminMenu extends Menu {
    private final Admin admin;

    AdminMenu(Admin admin) {
        this.admin = admin;
        option("Student Related Options", () -> new StudentManagementMenu(admin).run());
        option("Course Related Options", () -> new CourseManagementMenu(admin).run());
        option("Grade Related Options", () -> new GradeManagementMenu(admin).run());
        option("Admin Related Options", () -> new AdminManagementMenu(admin).run());
    }

    @Override
    protected String title() {
        return "Admin Menu  (" + admin.describe() + ")";
    }

    @Override
    protected String exitLabel() {
        return "Logout";
    }
}
