package db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import model.Course;
import model.GradingComponent;

// SQL for courses, course_prerequisites and grading_components.
public class CourseDAO implements Repository<Course, String> {

    // Inserts the course row plus its prerequisites and grading components.
    @Override
    public void insert(Connection conn, Course c) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO courses (course_id, name, credits, capacity) VALUES (?, ?, ?, ?)")) {
            ps.setString(1, c.getId());
            ps.setString(2, c.getName());
            ps.setInt(3, c.getCredits());
            ps.setInt(4, c.getCapacity());
            ps.executeUpdate();
        }
        insertPrerequisites(conn, c);
        insertComponents(conn, c);
    }

    // Updates the course row and replaces its prerequisites and components.
    @Override
    public void update(Connection conn, Course c) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE courses SET name = ?, credits = ?, capacity = ? WHERE course_id = ?")) {
            ps.setString(1, c.getName());
            ps.setInt(2, c.getCredits());
            ps.setInt(3, c.getCapacity());
            ps.setString(4, c.getId());
            ps.executeUpdate();
        }
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM course_prerequisites WHERE course_id = ?")) {
            ps.setString(1, c.getId());
            ps.executeUpdate();
        }
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM grading_components WHERE course_id = ?")) {
            ps.setString(1, c.getId());
            ps.executeUpdate();
        }
        insertPrerequisites(conn, c);
        insertComponents(conn, c);
    }

    // enrollments, prerequisites and components are deleted too (ON DELETE CASCADE)
    @Override
    public void delete(Connection conn, String courseId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM courses WHERE course_id = ?")) {
            ps.setString(1, courseId);
            ps.executeUpdate();
        }
    }

    public int count(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM courses");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        }
    }

    @Override
    public Course findById(Connection conn, String courseId) throws SQLException {
        for (Course c : listAll(conn)) {
            if (c.getId().equals(courseId)) {
                return c;
            }
        }
        return null;
    }

    // locks the course row so two people can't take the last seat at the same time
    public int lockAndGetCapacity(Connection conn, String courseId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT capacity FROM courses WHERE course_id = ? FOR UPDATE")) {
            ps.setString(1, courseId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : -1;
            }
        }
    }

    // All courses with prerequisites, components and seat counts.
    @Override
    public List<Course> findAll(Connection conn) throws SQLException {
        return listAll(conn);
    }

    public List<Course> listAll(Connection conn) throws SQLException {
        Map<String, Course> courses = new LinkedHashMap<>();
        String sql = """
                SELECT c.course_id, c.name, c.credits, c.capacity,
                       COALESCE(SUM(e.status = 'ENROLLED'), 0)   AS enrolled,
                       COALESCE(SUM(e.status = 'PRIORITY'), 0)   AS priority,
                       COALESCE(SUM(e.status = 'WAITLISTED'), 0) AS waitlisted
                FROM courses c
                LEFT JOIN enrollments e ON e.course_id = c.course_id
                GROUP BY c.course_id, c.name, c.credits, c.capacity
                ORDER BY c.course_id
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Course c = new Course(rs.getString("course_id"), rs.getString("name"),
                        rs.getInt("credits"), rs.getInt("capacity"));
                c.setSeatCounts(rs.getInt("enrolled"), rs.getInt("priority"), rs.getInt("waitlisted"));
                courses.put(c.getId(), c);
            }
        }

        Map<String, List<String>> prereqs = new HashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT course_id, prerequisite_id FROM course_prerequisites ORDER BY prerequisite_id");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                prereqs.computeIfAbsent(rs.getString(1), k -> new ArrayList<>()).add(rs.getString(2));
            }
        }

        Map<String, List<GradingComponent>> components = new HashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT component_id, course_id, name, weight FROM grading_components ORDER BY component_id");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                components.computeIfAbsent(rs.getString("course_id"), k -> new ArrayList<>())
                        .add(new GradingComponent(rs.getInt("component_id"), rs.getString("name"), rs.getInt("weight")));
            }
        }

        for (Course c : courses.values()) {
            c.setPrerequisites(prereqs.getOrDefault(c.getId(), List.of()));
            c.restoreComponents(components.getOrDefault(c.getId(), List.of()));
        }
        return new ArrayList<>(courses.values());
    }

    // course -> its prerequisites, used to check for loops
    public Map<String, List<String>> prerequisiteGraph(Connection conn) throws SQLException {
        Map<String, List<String>> graph = new HashMap<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT course_id, prerequisite_id FROM course_prerequisites");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                graph.computeIfAbsent(rs.getString(1), k -> new ArrayList<>()).add(rs.getString(2));
            }
        }
        return graph;
    }

    // Courses that list courseId as a prerequisite.
    public List<String> dependentsOf(Connection conn, String courseId) throws SQLException {
        List<String> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT course_id FROM course_prerequisites WHERE prerequisite_id = ? ORDER BY course_id")) {
            ps.setString(1, courseId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(rs.getString(1));
                }
            }
        }
        return list;
    }

    private void insertPrerequisites(Connection conn, Course c) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO course_prerequisites (course_id, prerequisite_id) VALUES (?, ?)")) {
            for (String prereq : c.getPrerequisites()) {
                ps.setString(1, c.getId());
                ps.setString(2, prereq);
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private void insertComponents(Connection conn, Course c) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO grading_components (course_id, name, weight) VALUES (?, ?, ?)")) {
            for (GradingComponent gc : c.getComponents()) {
                ps.setString(1, c.getId());
                ps.setString(2, gc.getName());
                ps.setInt(3, gc.getWeight());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }
}
