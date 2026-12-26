package model;

// A student's login account (username = student ID)
public final class StudentUser extends User {
    private final String studentId;

    public StudentUser(int id, String passwordHash, String email, String studentId) {
        super(id, studentId, passwordHash, email);
        this.studentId = studentId;
    }

    @Override
    public Role getRole() {
        return Role.STUDENT;
    }

    @Override
    public String describe() {
        return "Student " + studentId;
    }

    public String getStudentId() {
        return studentId;
    }
}
