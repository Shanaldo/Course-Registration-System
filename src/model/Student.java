package model;

import java.util.Objects;
import util.Validators;

// A student; setters reject invalid data
public class Student implements Comparable<Student> {
    private final String id;
    private String name;
    private String email;

    public Student(String id, String name, String email) {
        if (!Validators.isStudentId(id)) {
            throw new ValidationException("Student ID must be exactly 7 digits.");
        }
        this.id = id;
        setName(name);
        setEmail(email);
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public String getEmail() { return email; }

    public final void setName(String name) {
        if (!Validators.isPersonName(name)) {
            throw new ValidationException(
                    "Name must have a first and last name, each starting with a capital letter.");
        }
        this.name = name;
    }

    public final void setEmail(String email) {
        if (!Validators.isEmail(email)) {
            throw new ValidationException("Please enter a valid email address.");
        }
        this.email = email;
    }

    // sort by name
    @Override
    public int compareTo(Student other) {
        return name.compareToIgnoreCase(other.name);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Student other && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return id + " - " + name;
    }
}
