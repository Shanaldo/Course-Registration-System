package app;

import java.util.List;
import java.time.format.DateTimeFormatter;
import model.Enrollment;
import model.EnrollmentStatus;
import model.Notification;
import model.Student;
import model.StudentUser;
import service.CourseService;
import service.GradeService;
import service.NotificationService;
import service.RegistrationService;
import service.StudentService;

// Student menu
class StudentMenu extends Menu {
    private final String studentId;
    private final StudentService students = new StudentService();
    private final CourseService courses = new CourseService();
    private final RegistrationService registration = new RegistrationService();
    private final GradeService grades = new GradeService();
    private final NotificationService notifications = new NotificationService();
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a");

    StudentMenu(StudentUser user) {
        this.studentId = user.getStudentId();
        option("Enroll in Course", this::enroll, this::needCourses);
        option("View Enrolled Courses", () -> showByStatus("Enrolled Courses", EnrollmentStatus.ENROLLED));
        option("Display All Courses", () -> Reports.allCourses(courses.listAll()), this::needCourses);
        option("Undo Last Registration", this::undo);
        option("Remove Course", this::removeCourse);
        option("View Completed Courses", () -> showByStatus("Completed Courses", EnrollmentStatus.COMPLETED));
        option("View Failed Courses", () -> showByStatus("Failed Courses", EnrollmentStatus.FAILED));
        option("View Personal Details", this::personalDetails);
        option("View Course Grades & GPA", () -> Reports.gradesAndGpa(studentId, grades));
        option("View Waitlist Positions", () -> queuePositions(EnrollmentStatus.WAITLISTED));
        option("View Priority Queue Positions", () -> queuePositions(EnrollmentStatus.PRIORITY));
        option("View Notifications", this::viewNotifications);
    }

    @Override
    protected String title() {
        return "Student Menu  (" + studentId + ")";
    }

    @Override
    protected String exitLabel() {
        return "Logout";
    }

    // shows new notifications at login
    @Override
    protected void onOpen() {
        List<Notification> fresh = notifications.collectNew(studentId);
        if (fresh.isEmpty()) {
            return;
        }
        StringBuilder sb = new StringBuilder("*** You have " + fresh.size() + " new notification"
                + (fresh.size() == 1 ? "" : "s") + " ***");
        for (Notification n : fresh) {
            sb.append("\n  - ").append(n.message())
                    .append(n.createdAt() == null ? "" : "  (" + n.createdAt().format(WHEN) + ")");
        }
        ConsoleIO.say(sb.toString());
    }

    private void viewNotifications() {
        ConsoleIO.heading("Notifications");
        List<String[]> rows = ConsoleIO.rows();
        for (Notification n : notifications.recent(studentId)) {
            rows.add(new String[]{n.createdAt() == null ? "" : n.createdAt().format(WHEN), n.message()});
        }
        ConsoleIO.table(new String[]{"When", "Message"}, rows);
    }

    private boolean needCourses() {
        if (courses.hasAny()) {
            return true;
        }
        ConsoleIO.problem("No courses are available yet. Please check back later.");
        return false;
    }

    private void enroll() {
        String courseId = ConsoleIO.line("Enter course ID to enroll in: ").toUpperCase();
        if (registration.hasCompleted(studentId, courseId)
                && !ConsoleIO.yes("You have already passed this course. Are you sure you want to retake it?")) {
            ConsoleIO.say("Enrollment cancelled.");
            return;
        }
        ConsoleIO.say(registration.register(studentId, courseId));
    }

    private void undo() {
        if (ConsoleIO.yes("Undo your most recent registration?")) {
            ConsoleIO.say(registration.undoLast(studentId));
        }
    }

    private void removeCourse() {
        String courseId = ConsoleIO.line("Enter course ID to remove: ").toUpperCase();
        ConsoleIO.say(registration.drop(studentId, courseId));
    }

    private void showByStatus(String title, EnrollmentStatus status) {
        ConsoleIO.heading(title);
        List<String[]> rows = ConsoleIO.rows();
        for (Enrollment e : registration.listForStudent(studentId)) {
            if (e.getStatus() == status) {
                rows.add(row(e, ""));
            }
        }
        // include grades from removed courses
        if (status == EnrollmentStatus.COMPLETED || status == EnrollmentStatus.FAILED) {
            for (Enrollment e : grades.archivedRecords(studentId)) {
                if (e.getStatus() == status) {
                    rows.add(row(e, " (archived)"));
                }
            }
        }
        ConsoleIO.table(new String[]{"Course", "Name", "Credits", "Grade"}, rows);
    }

    private static String[] row(Enrollment e, String suffix) {
        return new String[]{e.getCourseId(), e.getCourseName() + suffix, String.valueOf(e.getCredits()),
                e.getLetterGrade() == null ? "" : e.getLetterGrade()};
    }

    private void personalDetails() {
        Student s = students.get(studentId);
        List<Enrollment> all = registration.listForStudent(studentId);
        List<Enrollment> transcript = grades.transcript(studentId);
        ConsoleIO.heading("Personal Details");
        System.out.println("  ID:                " + s.getId());
        System.out.println("  Name:              " + s.getName());
        System.out.println("  Email:             " + s.getEmail());
        System.out.println("  Enrolled courses:  " + count(all, EnrollmentStatus.ENROLLED));
        System.out.println("  Completed courses: " + count(transcript, EnrollmentStatus.COMPLETED));
        System.out.println("  Failed courses:    " + count(transcript, EnrollmentStatus.FAILED));
        System.out.printf("  GPA:               %.2f%n", GradeService.gpa(transcript));
    }

    private void queuePositions(EnrollmentStatus queue) {
        ConsoleIO.heading(queue.getLabel() + " Positions");
        List<String[]> rows = ConsoleIO.rows();
        for (Enrollment e : registration.listForStudent(studentId)) {
            if (e.getStatus() == queue) {
                rows.add(new String[]{e.getCourseId(), e.getCourseName(), registration.queuePosition(e)});
            }
        }
        ConsoleIO.table(new String[]{"Course", "Name", "Position"}, rows);
    }

    private static long count(List<Enrollment> list, EnrollmentStatus status) {
        return list.stream().filter(e -> e.getStatus() == status).count();
    }
}
