package service;

import db.CourseDAO;
import db.Database;
import db.EnrollmentDAO;
import db.NotificationDAO;
import db.StudentDAO;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import model.Course;
import model.Enrollment;
import model.EnrollmentStatus;
import model.QueueEntry;
import model.RegistrationHistory;
import model.Student;

// Registering, dropping and undoing; the Course object decides who gets a seat
public class RegistrationService {
    private final EnrollmentDAO enrollments = new EnrollmentDAO();
    private final CourseDAO courses = new CourseDAO();
    private final StudentDAO students = new StudentDAO();
    private final NotificationDAO notifications = new NotificationDAO();

    // loading the roster

    // loads the course with its enrolled list and queues (locks the course row)
    Course loadRoster(Connection conn, String courseId) throws SQLException {
        if (courses.lockAndGetCapacity(conn, courseId) < 0) {
            throw new ServiceException("No course found with ID " + courseId + ".");
        }
        Course course = courses.findById(conn, courseId);

        List<Student> enrolled = new ArrayList<>();
        for (Enrollment e : enrollments.listByCourse(conn, courseId, EnrollmentStatus.ENROLLED)) {
            enrolled.add(toStudent(e));
        }
        course.loadRoster(enrolled,
                queueEntries(conn, enrollments.listByCourse(conn, courseId, EnrollmentStatus.PRIORITY)),
                queueEntries(conn, enrollments.listByCourse(conn, courseId, EnrollmentStatus.WAITLISTED)));
        return course;
    }

    private List<QueueEntry> queueEntries(Connection conn, List<Enrollment> rows) throws SQLException {
        List<QueueEntry> list = new ArrayList<>();
        for (Enrollment e : rows) {
            list.add(new QueueEntry(e.getId(), toStudent(e), e.getRequestedAt(),
                    enrollments.creditsEarned(conn, e.getStudentId())));
        }
        return list;
    }

    private static Student toStudent(Enrollment e) {
        return new Student(e.getStudentId(), e.getStudentName(), e.getStudentEmail());
    }

    // roster for displaying
    public Course roster(String courseId) {
        return Database.query(conn -> loadRoster(conn, courseId));
    }

    // registering

    // true if the student already passed this course
    public boolean hasCompleted(String studentId, String courseId) {
        return Database.query(conn -> enrollments.completedCourseIds(conn, studentId).contains(courseId));
    }

    // registers a student and returns the result message
    public String register(String studentId, String courseId) {
        return Database.transaction(conn -> {
            Student student = students.findById(conn, studentId);
            if (student == null) {
                throw new ServiceException("No student found with ID " + studentId + ".");
            }
            Course course = loadRoster(conn, courseId);

            EnrollmentStatus current = course.statusOf(studentId);
            if (current != null) {
                throw new ServiceException(student.getName() + " is already in " + courseId
                        + " (" + current.getLabel().toLowerCase() + ").");
            }

            Set<String> passed = enrollments.completedCourseIds(conn, studentId);
            List<String> missing = new ArrayList<>();
            for (String prereq : course.getPrerequisites()) {
                if (!passed.contains(prereq)) {
                    missing.add(prereq);
                }
            }
            if (!missing.isEmpty()) {
                List<String> described = new ArrayList<>();
                for (String m : missing) {
                    Course pre = courses.findById(conn, m);
                    described.add(pre == null ? m + " (not offered yet)" : m + " (" + pre.getName() + ")");
                }
                throw new ServiceException(student.getName() + " can't enroll in " + courseId + " yet. "
                        + "These prerequisite courses must be passed first: " + String.join(", ", described) + ".");
            }

            boolean priority = !courses.dependentsOf(conn, courseId).isEmpty();
            QueueEntry request = new QueueEntry(0, student, LocalDateTime.now(),
                    enrollments.creditsEarned(conn, studentId));
            EnrollmentStatus result = course.admit(request, priority);   // the Course decides
            enrollments.insert(conn, studentId, courseId, result);       // then we save it

            if (result == EnrollmentStatus.ENROLLED) {
                return student.getName() + " is now enrolled in " + course.getName() + ".";
            }
            return course.getName() + " is full. " + student.getName() + " was added to the "
                    + result.getLabel().toLowerCase() + " (position " + course.positionOf(studentId)
                    + " of " + (result == EnrollmentStatus.PRIORITY ? course.getPriorityCount() : course.getWaitlistCount())
                    + ").";
        });
    }

    // dropping

    // drops a student from a course
    public String drop(String studentId, String courseId) {
        Enrollment e = Database.query(conn -> enrollments.findActive(conn, studentId, courseId));
        if (e == null) {
            throw new ServiceException("Student " + studentId + " is not registered for " + courseId + ".");
        }
        return dropEnrollment(e.getId(), false);
    }

    // removes a student only if they are in the given list
    public String dropFrom(String studentId, String courseId, EnrollmentStatus expected) {
        Enrollment e = Database.query(conn -> enrollments.findActive(conn, studentId, courseId));
        if (e == null || e.getStatus() != expected) {
            throw new ServiceException("Student " + studentId + " is not in the "
                    + expected.getLabel().toLowerCase() + " for " + courseId + ".");
        }
        return dropEnrollment(e.getId(), false);
    }

    // removes a registration and fills the freed seat
    public String dropEnrollment(int enrollmentId, boolean deleteRow) {
        return Database.transaction(conn -> {
            Enrollment e = enrollments.findById(conn, enrollmentId);
            if (e == null || !e.getStatus().isActive()) {
                throw new ServiceException("That registration is no longer active.");
            }
            Course course = loadRoster(conn, e.getCourseId());
            EnrollmentStatus wasIn = course.remove(e.getStudentId());
            if (deleteRow) {
                enrollments.delete(conn, enrollmentId);
            } else {
                enrollments.updateStatus(conn, enrollmentId, EnrollmentStatus.DROPPED);
            }

            StringBuilder msg = new StringBuilder(e.getStudentName() + " was removed from "
                    + e.getCourseId() + " (" + (wasIn == null ? e.getStatus() : wasIn).getLabel().toLowerCase() + ").");
            for (String name : promoteWhileSeatsFree(conn, course)) {
                msg.append("\n").append(name).append(" moved up from the queue and is now enrolled.");
            }
            return msg.toString();
        });
    }

    // fills any free seats from the queues
    List<String> fillOpenSeats(Connection conn, String courseId) throws SQLException {
        return promoteWhileSeatsFree(conn, loadRoster(conn, courseId));
    }

    private List<String> promoteWhileSeatsFree(Connection conn, Course course) throws SQLException {
        List<String> promoted = new ArrayList<>();
        while (true) {
            // promoteNext uses the priority queue first
            String queue = course.getPriorityCount() > 0 ? "priority queue" : "waitlist";
            QueueEntry next = course.promoteNext();                           // the Course picks who's next
            if (next == null) {
                break;
            }
            enrollments.updateStatus(conn, next.enrollmentId(), EnrollmentStatus.ENROLLED);
            notifications.add(conn, next.student().getId(), "Good news! A seat opened in " + course.getId()
                    + " (" + course.getName() + ") and you moved up from the " + queue + ". You are now enrolled.");
            promoted.add(next.student().getName());
        }
        return promoted;
    }

    // undo

    // undoes the student's latest registration
    public String undoLast(String studentId) {
        RegistrationHistory history = Database.query(
                conn -> new RegistrationHistory(enrollments.listActiveOldestFirst(conn, studentId)));
        return undo(history);
    }

    // undoes the latest registration by anyone
    public String undoLastOverall() {
        RegistrationHistory history = Database.query(
                conn -> new RegistrationHistory(enrollments.listActiveOldestFirst(conn, null)));
        return undo(history);
    }

    private String undo(RegistrationHistory history) {
        Enrollment latest = history.undo();
        if (latest == null) {
            throw new ServiceException("There is no registration to undo.");
        }
        return dropEnrollment(latest.getId(), true);
    }

    // reading

    public boolean anyActive() {
        return Database.query(conn -> enrollments.countAll(conn,
                EnrollmentStatus.ENROLLED, EnrollmentStatus.PRIORITY, EnrollmentStatus.WAITLISTED) > 0);
    }

    public List<Enrollment> listForStudent(String studentId) {
        return Database.query(conn -> enrollments.listByStudent(conn, studentId));
    }

    // queue position like "3 of 7"
    public String queuePosition(Enrollment e) {
        if (!e.getStatus().isQueued()) {
            return "";
        }
        Course course = roster(e.getCourseId());
        int size = e.getStatus() == EnrollmentStatus.PRIORITY ? course.getPriorityCount() : course.getWaitlistCount();
        return course.positionOf(e.getStudentId()) + " of " + size;
    }
}
