package app;

import model.Admin;
import service.AdminService;
import service.CourseService;
import service.GradeService;
import service.RegistrationService;
import service.StudentService;

// Base class for the four admin sections (shared services and checks)
abstract class AdminSection extends Menu {
    protected final Admin admin;
    protected final StudentService students = new StudentService();
    protected final CourseService courses = new CourseService();
    protected final RegistrationService registration = new RegistrationService();
    protected final GradeService grades = new GradeService();
    protected final AdminService admins = new AdminService();

    protected AdminSection(Admin admin) {
        this.admin = admin;
    }

    @Override
    protected String exitLabel() {
        return "Back to Admin Menu";
    }

    // checks that print a message and return false if an option can't be used yet

    protected boolean needStudents() {
        if (students.hasAny()) {
            return true;
        }
        ConsoleIO.problem("No students available. Add a student first (Student Related Options > Add Student).");
        return false;
    }

    protected boolean needCourses() {
        if (courses.hasAny()) {
            return true;
        }
        ConsoleIO.problem("No courses available. Add a course first (Course Related Options > Add Course).");
        return false;
    }

    protected boolean needRegistrations() {
        if (registration.anyActive()) {
            return true;
        }
        ConsoleIO.problem("No students are enrolled or waiting in any course yet.");
        return false;
    }

    protected boolean needEnrolledStudents() {
        if (grades.anyoneEnrolled()) {
            return true;
        }
        ConsoleIO.problem("No students are enrolled in any course yet, so there is nobody to grade.");
        return false;
    }

    protected boolean needGrades() {
        if (grades.anyGrades()) {
            return true;
        }
        ConsoleIO.problem("No grades have been entered yet (Grade Related Options > Enter Grades for a Course).");
        return false;
    }

    protected boolean needAdminViewer() {
        if (admin.canViewAdmins()) {
            return true;
        }
        ConsoleIO.problem("You do not have permission for this (Senior or Master Admin only).");
        return false;
    }

    protected boolean needMasterAdmin() {
        if (admin.canManageAdmins()) {
            return true;
        }
        ConsoleIO.problem("Only Master Admins can do this.");
        return false;
    }
}
