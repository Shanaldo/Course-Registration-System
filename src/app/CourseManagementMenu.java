package app;

import db.ArchiveDAO;
import java.util.ArrayList;
import java.util.List;
import model.Admin;
import model.Course;
import model.Enrollment;
import model.EnrollmentStatus;
import model.GradingComponent;
import model.ValidationException;

// Admin menu section: courses, enrollment and queues
class CourseManagementMenu extends AdminSection {

    CourseManagementMenu(Admin admin) {
        super(admin);
        option("Add Course", this::addCourse);
        option("Remove Course", this::removeCourse, this::needCourses);
        option("Modify Course", this::modifyCourse, this::needCourses);
        option("Enroll Student in Course", this::enrollStudent, () -> needCourses() && needStudents());
        option("Undo Last Registration", this::undoLast, this::needRegistrations);
        option("Display All Courses", () -> Reports.allCourses(courses.listAll()), this::needCourses);
        option("View Course Details", this::viewCourseDetails, this::needCourses);
        option("Remove Student from Course", () -> removeFrom(EnrollmentStatus.ENROLLED), this::needRegistrations);
        option("Remove Student from Waitlist", () -> removeFrom(EnrollmentStatus.WAITLISTED), this::needRegistrations);
        option("Remove Student from Priority Queue", () -> removeFrom(EnrollmentStatus.PRIORITY), this::needRegistrations);
        option("View Waitlist by Course ID", () -> viewQueue(EnrollmentStatus.WAITLISTED), this::needCourses);
        option("View Priority List by Course ID", () -> viewQueue(EnrollmentStatus.PRIORITY), this::needCourses);
        option("View Archived (Removed) Courses", this::viewArchive);
    }

    @Override
    protected String title() {
        return "Course Management";
    }

    // add / modify / remove

    private void addCourse() {
        String id = ConsoleIO.line("Enter course ID (e.g., CMP1001): ").toUpperCase();
        String name = ConsoleIO.line("Enter course name: ");
        int credits = ConsoleIO.integer("Enter course credits (0 or more): ");
        int capacity = ConsoleIO.integer("Enter course capacity (1 or more): ");
        Course course = new Course(id, name, credits, capacity); // the Course validates these
        course.setPrerequisites(splitIds(ConsoleIO.line(
                "Enter prerequisites as a comma-separated list (e.g., CMP1001,CMP2001), or leave empty for none: ")));
        readComponents(course);
        courses.add(course);
        ConsoleIO.say("Course " + id + " added successfully.");
        remindAboutMissing(course);
    }

    private void modifyCourse() {
        String id = ConsoleIO.line("Enter course ID to modify: ").toUpperCase();
        Course c = courses.get(id);
        if (c == null) {
            ConsoleIO.problem("Course with ID " + id + " not found.");
            return;
        }
        ConsoleIO.say("Press Enter to keep the current value.");
        ConsoleIO.gap();
        String name = ConsoleIO.line("New name [" + c.getName() + "]: ");
        String credits = ConsoleIO.line("New credits [" + c.getCredits() + "]: ");
        String capacity = ConsoleIO.line("New capacity [" + c.getCapacity() + "]: ");
        String prereqs = ConsoleIO.line("New prerequisites [" + c.getPrerequisitesText()
                + "] (comma-separated, \"none\" to clear): ");
        try {
            if (!name.isEmpty()) {
                c.setName(name);
            }
            if (!credits.isEmpty()) {
                c.setCredits(Integer.parseInt(credits));
            }
            if (!capacity.isEmpty()) {
                c.setCapacity(Integer.parseInt(capacity));
            }
        } catch (NumberFormatException e) {
            ConsoleIO.problem("Credits and capacity must be whole numbers. Nothing was changed.");
            return;
        }
        if (prereqs.equalsIgnoreCase("none")) {
            c.setPrerequisites(List.of());
        } else if (!prereqs.isEmpty()) {
            c.setPrerequisites(splitIds(prereqs));
        }
        if (ConsoleIO.yes("Change the grading components? Currently: " + componentsText(c))) {
            readComponents(c);
        }
        ConsoleIO.say(courses.update(c));
        remindAboutMissing(c);
    }

    // reminds the admin about prerequisites that don't exist yet
    private void remindAboutMissing(Course course) {
        List<String> missing = courses.missingPrerequisites(course);
        if (!missing.isEmpty()) {
            ConsoleIO.say("Reminder: " + String.join(", ", missing)
                    + (missing.size() == 1 ? " hasn't" : " haven't") + " been created yet. Students can't register for "
                    + course.getId() + " until " + (missing.size() == 1 ? "it exists and they've passed it." : "those exist and they've passed them."));
        }
    }

    private void removeCourse() {
        String id = ConsoleIO.line("Enter course ID to remove: ").toUpperCase();
        if (courses.get(id) == null) {
            ConsoleIO.problem("Course with ID " + id + " not found.");
            return;
        }
        List<String> dependents = courses.dependentsOf(id);
        if (!dependents.isEmpty()) {
            ConsoleIO.say("Note: " + id + " is a prerequisite for: " + String.join(", ", dependents) + ".\n"
                    + "Those courses will still require it. Students who already passed " + id
                    + " still qualify; others can't register for them until " + id + " is added again.\n"
                    + "(To drop the requirement instead, modify those courses.)");
        }
        int history = courses.gradedCount(id);
        if (history > 0) {
            ConsoleIO.say("Note: " + history + " grade/history record(s) will be moved to the archive (kept, not deleted).");
        }
        ConsoleIO.gap();
        if (ConsoleIO.yes("Are you sure you want to remove " + id + "?")) {
            int archived = courses.remove(id, admin.getUsername());
            ConsoleIO.say("Course " + id + " removed successfully."
                    + (archived > 0 ? " " + archived + " record(s) moved to the archive." : "")
                    + "\nIf you add " + id + " again later, it starts fresh; the old records stay archived.");
        }
    }

    // asks until the weights add up to 100
    private void readComponents(Course course) {
        while (true) {
            int count = ConsoleIO.integer("How many grading components are there? ");
            List<GradingComponent> list = new ArrayList<>();
            try {
                for (int i = 1; i <= count; i++) {
                    ConsoleIO.say("Component " + i + ":");
                    String name = ConsoleIO.line("  Name (e.g., Coursework): ");
                    int weight = (int) ConsoleIO.number("  Weight as a percentage (e.g., 40): ", 0, 100);
                    list.add(new GradingComponent(name, weight));
                }
                course.setComponents(list);
                return;
            } catch (ValidationException e) {
                ConsoleIO.problem(e.getMessage() + " Please re-enter all components.");
            }
        }
    }

    // enrollment

    private void enrollStudent() {
        String studentId = ConsoleIO.line("Enter student ID to enroll: ");
        String courseId = ConsoleIO.line("Enter course ID: ").toUpperCase();
        if (registration.hasCompleted(studentId, courseId)
                && !ConsoleIO.yes("The student already passed this course. Re-enroll them anyway?")) {
            ConsoleIO.say("Enrollment cancelled.");
            return;
        }
        ConsoleIO.say(registration.register(studentId, courseId));
    }

    private void undoLast() {
        if (ConsoleIO.yes("Undo the most recent registration in the system?")) {
            ConsoleIO.say(registration.undoLastOverall());
        }
    }

    private void removeFrom(EnrollmentStatus status) {
        String studentId = ConsoleIO.line("Enter student ID: ");
        String courseId = ConsoleIO.line("Enter course ID: ").toUpperCase();
        ConsoleIO.say(registration.dropFrom(studentId, courseId, status));
    }

    // viewing

    private void viewCourseDetails() {
        String id = ConsoleIO.line("Enter course ID to view details: ").toUpperCase();
        if (courses.get(id) == null) {
            ConsoleIO.problem("Course with ID " + id + " not found.");
            return;
        }
        Course c = registration.roster(id);
        ConsoleIO.heading(c.getId() + " - " + c.getName());
        System.out.println("  Credits:       " + c.getCredits());
        System.out.println("  Seats:         " + c.getEnrolledCount() + " of " + c.getCapacity() + " filled");
        System.out.println("  Prerequisites: " + c.getPrerequisitesText());
        System.out.println("  Grading:       " + componentsText(c));
        ConsoleIO.say("  Enrolled (LinkedList):");
        Reports.enrolled(c);
        ConsoleIO.say("  Priority queue (PriorityQueue: most credits earned first, then earliest request):");
        Reports.queue(c.getPriorityQueueInOrder(), true);
        ConsoleIO.say("  Waitlist (Queue: first come, first served):");
        Reports.queue(c.getWaitlistInOrder(), false);
    }

    private void viewQueue(EnrollmentStatus status) {
        String id = ConsoleIO.line("Enter course ID: ").toUpperCase();
        if (courses.get(id) == null) {
            ConsoleIO.problem("Course with ID " + id + " not found.");
            return;
        }
        Course c = registration.roster(id);
        if (status == EnrollmentStatus.PRIORITY) {
            ConsoleIO.heading("Priority queue for " + id + " (in the order seats will be given)");
            Reports.queue(c.getPriorityQueueInOrder(), true);
        } else {
            ConsoleIO.heading("Waitlist for " + id + " (in the order seats will be given)");
            Reports.queue(c.getWaitlistInOrder(), false);
        }
    }

    // lists archived courses and shows the records of one
    private void viewArchive() {
        List<ArchiveDAO.ArchivedCourse> archives = courses.listArchives();
        ConsoleIO.heading("Archived (Removed) Courses");
        List<String[]> rows = ConsoleIO.rows();
        for (ArchiveDAO.ArchivedCourse a : archives) {
            rows.add(new String[]{String.valueOf(a.archiveId()), a.courseId(), a.name(),
                    String.valueOf(a.credits()), a.archivedAt(), a.archivedBy(), String.valueOf(a.records())});
        }
        ConsoleIO.table(new String[]{"Archive #", "Course", "Name", "Credits", "Removed on", "Removed by", "Records"}, rows);
        if (archives.isEmpty()) {
            return;
        }
        String pick = ConsoleIO.line("Enter an archive # to see its records (or press Enter to go back): ");
        if (pick.isEmpty()) {
            return;
        }
        ArchiveDAO.ArchivedCourse chosen = null;
        for (ArchiveDAO.ArchivedCourse a : archives) {
            if (String.valueOf(a.archiveId()).equals(pick)) {
                chosen = a;
            }
        }
        if (chosen == null) {
            ConsoleIO.problem("No archive with number " + pick + ".");
            return;
        }
        ConsoleIO.heading(chosen.courseId() + " - " + chosen.name() + " (removed " + chosen.archivedAt() + ")");
        System.out.println("  Prerequisites: " + chosen.prerequisites());
        System.out.println("  Grading:       " + chosen.grading());
        ConsoleIO.gap();
        List<String[]> recs = ConsoleIO.rows();
        for (Enrollment e : courses.archivedRecords(chosen.archiveId())) {
            recs.add(new String[]{e.getStudentId(), e.getStudentName(), e.getStatus().getLabel(),
                    e.getFinalPercentage() == null ? "" : e.getFinalPercentage() + "%",
                    e.getLetterGrade() == null ? "" : e.getLetterGrade()});
        }
        ConsoleIO.table(new String[]{"Student ID", "Name", "Status", "Final %", "Grade"}, recs);
    }

    // helpers

    private static List<String> splitIds(String input) {
        List<String> ids = new ArrayList<>();
        for (String part : input.split(",")) {
            if (!part.isBlank()) {
                ids.add(part.trim().toUpperCase());
            }
        }
        return ids;
    }

    private static String componentsText(Course c) {
        List<String> parts = new ArrayList<>();
        for (GradingComponent gc : c.getComponents()) {
            parts.add(gc.toString());
        }
        return parts.isEmpty() ? "none" : String.join(", ", parts);
    }
}
