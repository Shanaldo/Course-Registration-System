package model;

// Where a student stands in a course
public enum EnrollmentStatus {
    ENROLLED("Enrolled"),
    PRIORITY("Priority queue"),
    WAITLISTED("Waitlist"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    DROPPED("Dropped");

    private final String label;

    EnrollmentStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public boolean isActive() {
        return this == ENROLLED || this == PRIORITY || this == WAITLISTED;
    }

    public boolean isQueued() {
        return this == PRIORITY || this == WAITLISTED;
    }
}
