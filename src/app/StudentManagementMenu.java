package app;

import java.util.List;
import model.Admin;
import model.Enrollment;
import model.Student;

// Admin menu section: students
class StudentManagementMenu extends AdminSection {

    StudentManagementMenu(Admin admin) {
        super(admin);
        option("Add Student", this::addStudent);
        option("Remove Student", this::removeStudent, this::needStudents);
        option("Modify Student", this::modifyStudent, this::needStudents);
        option("Display All Students", this::displayAll, this::needStudents);
        option("View Student Details", this::viewDetails, this::needStudents);
    }

    @Override
    protected String title() {
        return "Student Management";
    }

    private void addStudent() {
        String id = ConsoleIO.line("Enter student ID (7 digits): ");
        String name = ConsoleIO.line("Enter student name (e.g., John Doe): ");
        String email = ConsoleIO.line("Enter student email: ");
        students.add(id, name, email);
        ConsoleIO.say("Student added. They log in with their student ID as both username and password,\n"
                + "and must choose a new password the first time.");
    }

    private void removeStudent() {
        String id = ConsoleIO.line("Enter student ID to remove: ");
        ConsoleIO.say("This also deletes their login and their whole course and grade history.");
        ConsoleIO.gap();
        if (ConsoleIO.yes("Are you sure?")) {
            ConsoleIO.say(students.remove(id));
        }
    }

    private void modifyStudent() {
        String id = ConsoleIO.line("Enter student ID to modify: ");
        Student s = students.get(id);
        if (s == null) {
            ConsoleIO.problem("No student found with ID: " + id);
            return;
        }
        String name = ConsoleIO.line("New name [" + s.getName() + "] (Enter to keep): ");
        String email = ConsoleIO.line("New email [" + s.getEmail() + "] (Enter to keep): ");
        students.update(id, name.isEmpty() ? s.getName() : name, email.isEmpty() ? s.getEmail() : email);
        ConsoleIO.say("Student with ID " + id + " has been updated successfully.");
    }

    private void displayAll() {
        ConsoleIO.heading("All Students");
        List<String[]> rows = ConsoleIO.rows();
        for (Student s : students.search("")) {
            rows.add(new String[]{s.getId(), s.getName(), s.getEmail()});
        }
        ConsoleIO.table(new String[]{"ID", "Name", "Email"}, rows);
    }

    private void viewDetails() {
        String id = ConsoleIO.line("Enter student ID to view details: ");
        Student s = students.get(id);
        if (s == null) {
            ConsoleIO.problem("Student with ID " + id + " not found.");
            return;
        }
        ConsoleIO.heading("Student " + s.getId());
        System.out.println("  Name:  " + s.getName());
        System.out.println("  Email: " + s.getEmail());
        ConsoleIO.gap();
        List<String[]> rows = ConsoleIO.rows();
        for (Enrollment e : registration.listForStudent(id)) {
            rows.add(row(e, ""));
        }
        for (Enrollment e : grades.archivedRecords(id)) {
            rows.add(row(e, " (archived)"));
        }
        ConsoleIO.table(new String[]{"Course", "Name", "Status", "Final %", "Grade"}, rows);
        List<Enrollment> transcript = grades.transcript(id);
        System.out.printf("%n  GPA: %.2f   Credits earned: %d%n",
                service.GradeService.gpa(transcript), service.GradeService.creditsEarned(transcript));
    }

    private static String[] row(Enrollment e, String suffix) {
        return new String[]{e.getCourseId(), e.getCourseName(), e.getStatus().getLabel() + suffix,
                e.getFinalPercentage() == null ? "" : e.getFinalPercentage() + "%",
                e.getLetterGrade() == null ? "" : e.getLetterGrade()};
    }
}
