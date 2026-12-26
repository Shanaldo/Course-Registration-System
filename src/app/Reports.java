package app;

import java.util.List;
import model.Course;
import model.Enrollment;
import model.QueueEntry;
import model.Student;
import service.GradeService;

// Tables shared by the admin and student menus
final class Reports {
    private Reports() { }

    // all courses
    static void allCourses(List<Course> courses) {
        ConsoleIO.heading("All Courses");
        java.util.Set<String> existing = new java.util.HashSet<>();
        for (Course c : courses) {
            existing.add(c.getId());
        }
        boolean anyMissing = false;
        List<String[]> rows = ConsoleIO.rows();
        for (Course c : courses) {
            List<String> shown = new java.util.ArrayList<>();
            for (String p : c.getPrerequisites()) {
                shown.add(existing.contains(p) ? p : p + "*");
                anyMissing |= !existing.contains(p);
            }
            rows.add(new String[]{c.getId(), c.getName(), String.valueOf(c.getCredits()),
                    c.getEnrolledCount() + "/" + c.getCapacity(), String.valueOf(c.getPriorityCount()),
                    String.valueOf(c.getWaitlistCount()), shown.isEmpty() ? "None" : String.join(", ", shown)});
        }
        ConsoleIO.table(new String[]{"ID", "Name", "Credits", "Seats", "Priority", "Waitlist", "Prerequisites"}, rows);
        if (anyMissing) {
            ConsoleIO.say("  * not created yet");
        }
    }

    // transcript with GPA and credits
    static void gradesAndGpa(String studentId, GradeService grades) {
        List<Enrollment> transcript = grades.transcript(studentId);
        ConsoleIO.heading("Grades for student " + studentId);
        List<String[]> rows = ConsoleIO.rows();
        for (Enrollment e : transcript) {
            rows.add(new String[]{e.getCourseId(), e.getCourseName(), String.valueOf(e.getCredits()),
                    e.getFinalPercentage() + "%", e.getLetterGrade(),
                    e.getStatus().getLabel() + (e.isArchived() ? " (archived)" : "")});
        }
        ConsoleIO.table(new String[]{"Course", "Name", "Credits", "Final %", "Grade", "Result"}, rows);
        System.out.printf("%n  GPA: %.2f   Credits earned: %d%n",
                GradeService.gpa(transcript), GradeService.creditsEarned(transcript));
    }

    // enrolled students
    static void enrolled(Course course) {
        List<String[]> rows = ConsoleIO.rows();
        int n = 1;
        for (Student s : course.getEnrolled()) {
            rows.add(new String[]{String.valueOf(n++), s.getId(), s.getName()});
        }
        ConsoleIO.table(new String[]{"#", "Student ID", "Name"}, rows);
    }

    // a queue in the order seats will be given
    static void queue(List<QueueEntry> entries, boolean showCredits) {
        List<String[]> rows = ConsoleIO.rows();
        int n = 1;
        for (QueueEntry q : entries) {
            rows.add(showCredits
                    ? new String[]{String.valueOf(n++), q.student().getId(), q.student().getName(),
                            String.valueOf(q.creditsEarned())}
                    : new String[]{String.valueOf(n++), q.student().getId(), q.student().getName()});
        }
        ConsoleIO.table(showCredits ? new String[]{"#", "Student ID", "Name", "Credits earned"}
                : new String[]{"#", "Student ID", "Name"}, rows);
    }
}
