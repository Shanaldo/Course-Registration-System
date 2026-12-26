package service;

import db.Database;
import db.EnrollmentDAO;
import db.StudentDAO;
import db.UserDAO;
import java.util.ArrayList;
import java.util.List;
import model.Student;
import model.StudentUser;
import util.SecurityUtil;

// Adding, editing and removing students
public class StudentService {
    private final StudentDAO students = new StudentDAO();
    private final UserDAO users = new UserDAO();
    private final EnrollmentDAO enrollments = new EnrollmentDAO();
    private final RegistrationService registration = new RegistrationService();

    public List<Student> search(String text) {
        return Database.query(conn -> students.search(conn, text));
    }

    public boolean hasAny() {
        return Database.query(conn -> students.count(conn) > 0);
    }

    public Student get(String studentId) {
        return Database.query(conn -> students.findById(conn, studentId));
    }

    // creates the student and their login (password = student ID)
    public void add(String id, String name, String email) {
        String sid = id.trim();
        String semail = email.trim();
        Student student = new Student(sid, name.trim(), semail);

        Database.execute(conn -> {
            if (students.findById(conn, sid) != null) {
                throw new ServiceException("A student with ID " + sid + " already exists.");
            }
            if (students.emailTaken(conn, semail, null)) {
                throw new ServiceException("Another student already uses " + semail + ".");
            }
            if (users.findByUsername(conn, sid) != null) {
                throw new ServiceException("The username " + sid + " is already taken.");
            }
            students.insert(conn, student);

            StudentUser login = new StudentUser(0, SecurityUtil.hashPassword(sid), semail, sid);
            login.setMustChangePassword(true);
            users.insert(conn, login);
        });
    }

    public void update(String id, String name, String email) {
        String semail = email.trim();
        Database.execute(conn -> {
            Student student = students.findById(conn, id);
            if (student == null) {
                throw new ServiceException("No student found with ID " + id + ".");
            }
            student.setName(name.trim());
            student.setEmail(semail);
            if (students.emailTaken(conn, semail, id)) {
                throw new ServiceException("Another student already uses " + semail + ".");
            }
            students.update(conn, student);
            users.updateEmailForStudent(conn, id, semail); // keep login email in sync
        });
    }

    // lets a student change their own email
    public void updateOwnEmail(String id, String email) {
        Student s = get(id);
        if (s == null) {
            throw new ServiceException("Student not found.");
        }
        update(id, s.getName(), email);
    }

    // removes a student and gives their seats to the next in line
    public String remove(String studentId) {
        return Database.transaction(conn -> {
            if (students.findById(conn, studentId) == null) {
                throw new ServiceException("No student found with ID " + studentId + ".");
            }
            List<String> heldSeats = new ArrayList<>(enrollments.enrolledCourseIds(conn, studentId));
            students.delete(conn, studentId); // cascades to users + enrollments

            StringBuilder msg = new StringBuilder("Student " + studentId + " was removed.");
            for (String courseId : heldSeats) {
                for (String name : registration.fillOpenSeats(conn, courseId)) {
                    msg.append("\n").append(name).append(" moved up into ").append(courseId).append(".");
                }
            }
            return msg.toString();
        });
    }
}
