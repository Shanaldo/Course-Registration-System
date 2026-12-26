import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import model.Admin;
import model.Course;
import model.Enrollment;
import model.EnrollmentStatus;
import model.GradingComponent;
import model.QueueEntry;
import model.RegistrationHistory;
import model.Student;
import model.StudentUser;
import model.User;
import model.ValidationException;
import util.GradeScale;
import util.SecurityUtil;

// Tests for the model classes (no database needed)
public class ModelTests {
    private static int passed;
    private static int failed;

    public static void main(String[] args) {
        courseQueues();
        priorityQueueOrder();
        undoStack();
        validation();
        polymorphism();
        grading();
        security();
        System.out.println();
        System.out.println(failed == 0 ? "ALL " + passed + " TESTS PASSED" : failed + " FAILED, " + passed + " passed");
        System.exit(failed == 0 ? 0 : 1);
    }

    // helpers

    private static void check(boolean ok, String what) {
        System.out.println((ok ? "PASS  " : "FAIL  ") + what);
        if (ok) {
            passed++;
        } else {
            failed++;
        }
    }

    private static void expectInvalid(Runnable r, String what) {
        try {
            r.run();
            check(false, what + " (no error thrown)");
        } catch (ValidationException e) {
            check(true, what + " -> \"" + e.getMessage() + "\"");
        }
    }

    private static Student student(String id, String name) {
        return new Student(id, name, name.split(" ")[0].toLowerCase() + "@utech.edu.jm");
    }

    private static int seq;

    private static QueueEntry request(Student s, int credits) {
        seq++;
        return new QueueEntry(seq, s, LocalDateTime.of(2026, 12, 1, 9, 0).plusMinutes(seq), credits);
    }

    // tests

    private static void courseQueues() {
        System.out.println("\n-- Course: LinkedList / Queue / PriorityQueue --");
        Course c = new Course("CMP1002", "Programming Two", 4, 2);
        c.loadRoster(List.of(), List.of(), List.of());
        Student a = student("2100001", "Ann Brown");
        Student b = student("2100002", "Ben Clarke");
        Student d = student("2100003", "Dana Evans");
        Student e = student("2100004", "Eli Ford");
        Student f = student("2100005", "Faye Grant");

        check(c.admit(request(a, 0), false) == EnrollmentStatus.ENROLLED, "1st student gets a seat");
        check(c.admit(request(b, 0), false) == EnrollmentStatus.ENROLLED, "2nd student gets the last seat");
        check(c.admit(request(d, 0), false) == EnrollmentStatus.WAITLISTED, "full course: normal student -> waitlist");
        check(c.admit(request(e, 10), true) == EnrollmentStatus.PRIORITY, "full course: priority student -> priority queue");
        check(c.admit(request(f, 0), false) == EnrollmentStatus.WAITLISTED, "another normal student -> waitlist");
        expectInvalid(() -> c.admit(request(a, 0), false), "same student can't register twice");

        check(c.positionOf("2100005") == 2, "waitlist position of 2nd in line is 2");
        check(c.remove("2100001") == EnrollmentStatus.ENROLLED, "removing an enrolled student frees a seat");
        QueueEntry next = c.promoteNext();
        check(next != null && next.student().equals(e), "seat goes to the PRIORITY queue first (Eli)");
        check(c.promoteNext() == null, "no more seats: nobody else promoted");
        c.remove("2100002");
        check(c.promoteNext().student().equals(d), "then the waitlist, first come first served (Dana before Faye)");
        check(c.getEnrolled().size() == 2 && c.getWaitlistCount() == 1, "counts: 2 enrolled, 1 still waiting");
        expectInvalid(() -> c.setCapacity(1), "capacity can't drop below enrolled count");
    }

    private static void priorityQueueOrder() {
        System.out.println("\n-- PriorityQueue ordering (QueueEntry.compareTo) --");
        Course c = new Course("CMP2001", "Data Structures", 4, 1);
        c.loadRoster(List.of(student("2100009", "Zed Young")), List.of(), List.of());
        Student first = student("2200001", "Amy Hall");    // asks first, 8 credits
        Student senior = student("2200002", "Bob Irving"); // asks second, 30 credits
        Student tie = student("2200003", "Cal James");     // asks third, 30 credits
        c.admit(request(first, 8), true);
        c.admit(request(senior, 30), true);
        c.admit(request(tie, 30), true);
        List<QueueEntry> order = c.getPriorityQueueInOrder();
        check(order.get(0).student().equals(senior), "most credits earned is first (Bob, 30)");
        check(order.get(1).student().equals(tie), "same credits: earlier request wins (Bob before Cal)");
        check(order.get(2).student().equals(first), "fewest credits last (Amy, 8)");
        check(c.positionOf("2200001") == 3, "positionOf uses the real order (Amy is 3rd)");
    }

    private static void undoStack() {
        System.out.println("\n-- Undo history (Stack) --");
        List<Enrollment> oldestFirst = new ArrayList<>();
        for (String course : new String[]{"CMP1001", "MTH1001", "ENG1001"}) {
            Enrollment e = new Enrollment();
            e.setCourseId(course);
            oldestFirst.add(e);
        }
        RegistrationHistory history = new RegistrationHistory(oldestFirst);
        check(history.size() == 3, "3 registrations pushed");
        check(history.undo().getCourseId().equals("ENG1001"), "undo pops the LAST one first (ENG1001)");
        check(history.undo().getCourseId().equals("MTH1001"), "then the one before it (MTH1001)");
        history.undo();
        check(history.undo() == null && history.isEmpty(), "empty history: undo returns null");
    }

    private static void validation() {
        System.out.println("\n-- Encapsulation: objects refuse invalid data --");
        expectInvalid(() -> new Student("12345", "Ann Brown", "ann@x.com"), "student ID must be 7 digits");
        expectInvalid(() -> new Student("2100001", "ann brown", "ann@x.com"), "names must be capitalised");
        expectInvalid(() -> new Student("2100001", "Ann Brown", "not-an-email"), "email format checked");
        Student s = student("2100001", "Ann Brown");
        expectInvalid(() -> s.setName("Ann"), "setter also checks (needs first and last name)");
        check(s.getName().equals("Ann Brown"), "failed setter leaves the old value");
        expectInvalid(() -> new Course("cmp1001", "Programming", 3, 30), "course ID format");
        expectInvalid(() -> new Course("CMP1001", "Programming", -1, 30), "credits can't be negative");
        expectInvalid(() -> new Course("CMP1001", "Programming", 3, 0), "capacity at least 1");
        Course c = new Course("CMP1001", "Programming", 3, 30);
        expectInvalid(() -> c.setPrerequisites(List.of("CMP1001")), "course can't require itself");
        expectInvalid(() -> c.setComponents(List.of(new GradingComponent("Exam", 90))), "weights must total 100");
        expectInvalid(() -> new GradingComponent("Exam", 120), "weight between 0 and 100");
        expectInvalid(() -> new Admin(1, "boss", "x", "boss@x.com", 4), "admin level 1-3");
        check(student("2100001", "Ann Brown").equals(student("2100001", "Ann Brown")),
                "two Student objects with the same ID are equal");
    }

    private static void polymorphism() {
        System.out.println("\n-- Inheritance & polymorphism (User -> Admin / StudentUser) --");
        Admin master = new Admin(1, "shan", "x", "shan@x.com", Admin.LEVEL_MASTER);
        Admin senior = new Admin(2, "kim", "x", "kim@x.com", Admin.LEVEL_SENIOR);
        Admin basic = new Admin(3, "lee", "x", "lee@x.com", Admin.LEVEL_ADMIN);
        User student = new StudentUser(4, "x", "ann@x.com", "2100001");
        List<User> users = List.of(master, senior, student);
        List<String> descriptions = new ArrayList<>();
        for (User u : users) {
            descriptions.add(u.describe());
        }
        check(descriptions.equals(List.of("shan (Master Admin)", "kim (Senior Admin)", "Student 2100001")),
                "describe() is different per subclass: " + descriptions);
        check(student.getUsername().equals("2100001"), "a student's username is their ID");
        check(master.canManage(senior) && master.canManage(basic), "master can manage lower admins");
        check(!master.canManage(master), "nobody can manage themselves");
        check(!senior.canManage(basic) && senior.canViewAdmins(), "senior can view admins but not manage them");
        check(!basic.canViewAdmins(), "level-1 admin can't view admins");
    }

    private static void grading() {
        System.out.println("\n-- Grading --");
        Course c = new Course("CMP1001", "Programming One", 4, 30);
        c.setComponents(List.of(new GradingComponent("Coursework", 40), new GradingComponent("Final Exam", 60)));
        check(c.finalPercentage(List.of(80.0, 70.0)) == 74.0, "weighted total: 80*40% + 70*60% = 74");
        check(GradeScale.letterFor(74).equals("B") && GradeScale.isPassing(74), "74% is a B, passing");
        check(GradeScale.letterFor(54.99).equals("C-") && !GradeScale.isPassing(54.99), "54.99% is C-, failing");
        expectInvalid(() -> c.finalPercentage(List.of(80.0)), "one score needed per component");
    }

    private static void security() {
        System.out.println("\n-- Passwords --");
        String hash = SecurityUtil.hashPassword("Secret#123");
        check(SecurityUtil.verifyPassword("Secret#123", hash), "correct password verifies");
        check(!SecurityUtil.verifyPassword("Secret#124", hash), "wrong password rejected");
        check(!hash.equals(SecurityUtil.hashPassword("Secret#123")), "same password -> different hash (salted)");
    }
}
