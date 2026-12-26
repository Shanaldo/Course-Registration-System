package service;

import db.ArchiveDAO;
import db.Database;
import db.EnrollmentDAO;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import model.Enrollment;
import model.EnrollmentStatus;
import util.GradeScale;

// Entering and changing grades, transcripts and GPA
public class GradeService {
    private final EnrollmentDAO enrollments = new EnrollmentDAO();
    private final RegistrationService registration = new RegistrationService();
    private final ArchiveDAO archive = new ArchiveDAO();

    // true if anyone is enrolled
    public boolean anyoneEnrolled() {
        return Database.query(conn -> enrollments.countAll(conn, EnrollmentStatus.ENROLLED) > 0);
    }

    // true if any grades exist
    public boolean anyGrades() {
        return Database.query(conn -> enrollments.countAll(conn, EnrollmentStatus.COMPLETED, EnrollmentStatus.FAILED) > 0);
    }

    // enrolled students who can be graded
    public List<Enrollment> gradable(String courseId) {
        return Database.query(conn -> enrollments.listByCourse(conn, courseId, EnrollmentStatus.ENROLLED));
    }

    public List<Enrollment> graded(String courseId) {
        return Database.query(conn -> enrollments.listGradedByCourse(conn, courseId));
    }

    // result of saving grades
    public record GradingResult(int passed, int failed, List<String> movedUp) { }

    // saves all the grades in one transaction
    public GradingResult submitGrades(Map<Integer, Double> finalPercentages) {
        if (finalPercentages.isEmpty()) {
            throw new ServiceException("No complete rows to submit. Fill in every component for a student first.");
        }
        return Database.transaction(conn -> {
            int passed = 0;
            Set<String> courseIds = new LinkedHashSet<>();
            for (Map.Entry<Integer, Double> entry : finalPercentages.entrySet()) {
                double pct = checkPercentage(entry.getValue());
                Enrollment e = enrollments.findById(conn, entry.getKey());
                if (e == null || e.getStatus() != EnrollmentStatus.ENROLLED) {
                    throw new ServiceException("A student in this list is no longer enrolled. Refresh and try again.");
                }
                boolean pass = GradeScale.isPassing(pct);
                enrollments.setGrade(conn, e.getId(),
                        pass ? EnrollmentStatus.COMPLETED : EnrollmentStatus.FAILED,
                        pct, GradeScale.letterFor(pct));
                if (pass) {
                    passed++;
                }
                courseIds.add(e.getCourseId());
            }

            // after grading, give the freed seats to the students waiting
            List<String> movedUp = new ArrayList<>();
            for (String courseId : courseIds) {
                movedUp.addAll(registration.fillOpenSeats(conn, courseId));
            }
            return new GradingResult(passed, finalPercentages.size() - passed, movedUp);
        });
    }

    // changes a grade; letter and pass/fail follow the percentage
    public String changeGrade(int enrollmentId, double newPercentage) {
        double pct = checkPercentage(newPercentage);
        return Database.transaction(conn -> {
            Enrollment e = enrollments.findById(conn, enrollmentId);
            if (e == null || (e.getStatus() != EnrollmentStatus.COMPLETED && e.getStatus() != EnrollmentStatus.FAILED)) {
                throw new ServiceException("Only graded records can be changed.");
            }
            boolean pass = GradeScale.isPassing(pct);
            String letter = GradeScale.letterFor(pct);
            enrollments.setGrade(conn, enrollmentId,
                    pass ? EnrollmentStatus.COMPLETED : EnrollmentStatus.FAILED, pct, letter);
            return e.getStudentName() + " now has " + pct + "% (" + letter + ") in "
                    + e.getCourseId() + " - " + (pass ? "passed" : "failed") + ".";
        });
    }

    // all grades for a student, archived ones included
    public List<Enrollment> transcript(String studentId) {
        List<Enrollment> result = new ArrayList<>();
        for (Enrollment e : Database.query(conn -> enrollments.listByStudent(conn, studentId))) {
            if (e.getStatus() == EnrollmentStatus.COMPLETED || e.getStatus() == EnrollmentStatus.FAILED) {
                result.add(e);
            }
        }
        for (Enrollment e : archivedRecords(studentId)) {
            if (e.getStatus() == EnrollmentStatus.COMPLETED || e.getStatus() == EnrollmentStatus.FAILED) {
                result.add(e);
            }
        }
        return result;
    }

    // a student's archived records
    public List<Enrollment> archivedRecords(String studentId) {
        return Database.query(conn -> archive.recordsForStudent(conn, studentId));
    }

    // GPA weighted by credits
    public static double gpa(List<Enrollment> graded) {
        double points = 0;
        int credits = 0;
        for (Enrollment e : graded) {
            points += GradeScale.pointsFor(e.getLetterGrade()) * e.getCredits();
            credits += e.getCredits();
        }
        return credits == 0 ? 0.0 : Math.round(points / credits * 100.0) / 100.0;
    }

    public static int creditsEarned(List<Enrollment> graded) {
        int credits = 0;
        for (Enrollment e : graded) {
            if (e.getStatus() == EnrollmentStatus.COMPLETED) {
                credits += e.getCredits();
            }
        }
        return credits;
    }

    private double checkPercentage(Double pct) {
        if (pct == null || pct.isNaN() || pct < 0 || pct > 100) {
            throw new ServiceException("Percentages must be between 0 and 100.");
        }
        return Math.round(pct * 100.0) / 100.0;
    }
}
