package service;

import db.ArchiveDAO;
import db.CourseDAO;
import db.Database;
import db.EnrollmentDAO;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import model.Course;
import model.EnrollmentStatus;

// Adding, editing and removing courses
public class CourseService {
    private final CourseDAO courses = new CourseDAO();
    private final EnrollmentDAO enrollments = new EnrollmentDAO();
    private final ArchiveDAO archive = new ArchiveDAO();
    private final RegistrationService registration = new RegistrationService();

    public List<Course> listAll() {
        return Database.query(courses::listAll);
    }

    public boolean hasAny() {
        return Database.query(conn -> courses.count(conn) > 0);
    }

    public Course get(String courseId) {
        return Database.query(conn -> courses.findById(conn, courseId));
    }

    // prerequisites that haven't been created yet
    public List<String> missingPrerequisites(Course c) {
        Set<String> existing = new HashSet<>();
        for (Course other : listAll()) {
            existing.add(other.getId());
        }
        List<String> missing = new ArrayList<>();
        for (String prereq : c.getPrerequisites()) {
            if (!existing.contains(prereq)) {
                missing.add(prereq);
            }
        }
        return missing;
    }

    public List<String> dependentsOf(String courseId) {
        return Database.query(conn -> courses.dependentsOf(conn, courseId));
    }

    public void add(Course c) {
        requireComponents(c);
        Database.execute(conn -> {
            if (courses.findById(conn, c.getId()) != null) {
                throw new ServiceException("A course with ID " + c.getId() + " already exists.");
            }
            checkPrerequisites(courses.prerequisiteGraph(conn), courses.listAll(conn), c);
            courses.insert(conn, c);
        });
    }

    // saves changes; extra seats are filled from the queues
    public String update(Course c) {
        requireComponents(c);
        return Database.transaction(conn -> {
            if (courses.lockAndGetCapacity(conn, c.getId()) < 0) {
                throw new ServiceException("Course " + c.getId() + " no longer exists.");
            }
            int enrolled = enrollments.count(conn, c.getId(), EnrollmentStatus.ENROLLED);
            if (c.getCapacity() < enrolled) {
                throw new ServiceException("Capacity can't be lower than the " + enrolled
                        + " students already enrolled.");
            }
            checkPrerequisites(courses.prerequisiteGraph(conn), courses.listAll(conn), c);
            courses.update(conn, c);

            StringBuilder msg = new StringBuilder("Course " + c.getId() + " was updated.");
            for (String name : registration.fillOpenSeats(conn, c.getId())) {
                msg.append("\n").append(name).append(" moved up from the queue and is now enrolled.");
            }
            return msg.toString();
        });
    }

    // moves the course and its history to the archive, then deletes it
    public int remove(String courseId, String removedBy) {
        return Database.transaction(conn -> {
            Course course = courses.findById(conn, courseId);
            if (course == null) {
                throw new ServiceException("Course " + courseId + " does not exist.");
            }
            if (enrollments.countActive(conn, courseId) > 0) {
                throw new ServiceException("Course " + courseId
                        + " still has students enrolled or waiting, so it can't be removed. Remove them first.");
            }
            int archived = archive.archiveCourse(conn, course, removedBy);
            courses.delete(conn, courseId);
            return archived;
        });
    }

    public List<ArchiveDAO.ArchivedCourse> listArchives() {
        return Database.query(archive::listArchives);
    }

    public List<model.Enrollment> archivedRecords(int archiveId) {
        return Database.query(conn -> archive.recordsForArchive(conn, archiveId));
    }

    // number of grade/history records for a course
    public int gradedCount(String courseId) {
        return Database.query(conn -> enrollments.countGraded(conn, courseId));
    }

    // checks that need the database

    private void requireComponents(Course c) {
        if (c.getComponents().isEmpty()) {
            throw new ServiceException("Add at least one grading component.");
        }
    }

    // no self-reference and no loops (prerequisites may not exist yet)
    private void checkPrerequisites(Map<String, List<String>> graph, List<Course> all, Course c) {
        for (String prereq : c.getPrerequisites()) {
            if (prereq.equals(c.getId())) {
                throw new ServiceException("A course can't be its own prerequisite.");
            }
        }

        // look for a path from a prerequisite back to this course
        graph.put(c.getId(), c.getPrerequisites());
        for (String prereq : c.getPrerequisites()) {
            if (reaches(graph, prereq, c.getId())) {
                throw new ServiceException("Circular prerequisites: " + prereq
                        + " already (directly or indirectly) requires " + c.getId() + ".");
            }
        }
    }

    // depth-first search through the prerequisites
    private boolean reaches(Map<String, List<String>> graph, String start, String target) {
        Deque<String> stack = new ArrayDeque<>();
        Set<String> seen = new HashSet<>();
        stack.push(start);
        while (!stack.isEmpty()) {
            String current = stack.pop();
            if (current.equals(target)) {
                return true;
            }
            if (seen.add(current)) {
                for (String next : graph.getOrDefault(current, List.of())) {
                    stack.push(next);
                }
            }
        }
        return false;
    }
}
