package app;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import model.Admin;
import model.Course;
import model.Enrollment;
import model.GradingComponent;
import service.GradeService;
import util.GradeScale;

// Admin menu section: grades
class GradeManagementMenu extends AdminSection {

    GradeManagementMenu(Admin admin) {
        super(admin);
        option("View Grades for a Course", this::viewGradesForCourse, () -> needCourses() && needGrades());
        option("Enter Grades for a Course", this::enterGrades, () -> needCourses() && needEnrolledStudents());
        option("Modify a Student's Grade", this::modifyGrade, this::needGrades);
        option("View a Student's Grades & GPA",
                () -> Reports.gradesAndGpa(ConsoleIO.line("Enter student ID: "), grades), this::needStudents);
    }

    @Override
    protected String title() {
        return "Grade Management";
    }

    private void viewGradesForCourse() {
        String id = ConsoleIO.line("Enter course ID to view grades: ").toUpperCase();
        ConsoleIO.heading("Grades for " + id);
        List<String[]> rows = ConsoleIO.rows();
        for (Enrollment e : grades.graded(id)) {
            rows.add(new String[]{e.getStudentId(), e.getStudentName(), e.getFinalPercentage() + "%",
                    e.getLetterGrade(), e.getStatus().getLabel()});
        }
        ConsoleIO.table(new String[]{"Student ID", "Name", "Final %", "Grade", "Result"}, rows);
    }

    // asks for each component score and saves all grades at the end
    private void enterGrades() {
        String id = ConsoleIO.line("Enter course ID to enter grades: ").toUpperCase();
        Course c = courses.get(id);
        if (c == null) {
            ConsoleIO.problem("Course with ID " + id + " not found.");
            return;
        }
        List<Enrollment> enrolled = grades.gradable(id);
        if (enrolled.isEmpty()) {
            ConsoleIO.problem("No students are currently enrolled in " + c.getName() + ".");
            return;
        }
        ConsoleIO.say(GradeScale.describe());
        Map<Integer, Double> results = new LinkedHashMap<>();

        for (Enrollment e : enrolled) {
            ConsoleIO.say("Entering grades for: " + e.getStudentName() + " (ID: " + e.getStudentId() + ")");
            if (!ConsoleIO.yes("Grade this student now?")) {
                continue;
            }
            List<Double> scores = new ArrayList<>();
            for (GradingComponent gc : c.getComponents()) {
                scores.add(ConsoleIO.number("  Score out of 100 for \"" + gc.getName() + "\" (weight "
                        + gc.getWeight() + "%): ", 0, 100));
            }
            double total = c.finalPercentage(scores);
            ConsoleIO.say("  -> Weighted total: " + total + "%  -> Letter grade: " + GradeScale.letterFor(total)
                    + (GradeScale.isPassing(total) ? "  (pass)" : "  (fail)"));
            results.put(e.getId(), total);
        }

        if (results.isEmpty()) {
            ConsoleIO.say("No grades entered.");
            return;
        }
        ConsoleIO.gap();
        if (ConsoleIO.yes("Save these " + results.size() + " grade(s)?")) {
            GradeService.GradingResult result = grades.submitGrades(results);
            StringBuilder msg = new StringBuilder("Grades saved. " + result.passed() + " passed, "
                    + result.failed() + " failed.");
            if (!result.movedUp().isEmpty()) {
                msg.append("\nTheir seats went to the next students waiting, who are now enrolled: ")
                        .append(String.join(", ", result.movedUp())).append('.');
            }
            ConsoleIO.say(msg.toString());
        }
    }

    private void modifyGrade() {
        String studentId = ConsoleIO.line("Enter student ID: ");
        String courseId = ConsoleIO.line("Enter course ID: ").toUpperCase();
        Enrollment record = null;
        for (Enrollment e : grades.transcript(studentId)) {
            if (e.getCourseId().equals(courseId) && !e.isArchived()) {
                record = e; // newest first, so the first match is the latest attempt
                break;
            }
        }
        if (record == null) {
            ConsoleIO.problem("No grade found for student " + studentId + " in " + courseId + ".\n"
                    + "(Grades from removed courses are archived and can't be changed.)");
            return;
        }
        ConsoleIO.say("Current grade: " + record.getFinalPercentage() + "% (" + record.getLetterGrade() + ")");
        ConsoleIO.gap();
        double pct = ConsoleIO.number("Enter the new final percentage (0-100): ", 0, 100);
        ConsoleIO.say(grades.changeGrade(record.getId(), pct));
    }
}
