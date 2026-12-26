package model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Queue;
import java.util.Set;
import java.util.HashSet;
import util.Validators;

// A course with its enrolled list, priority queue and waitlist
public class Course {
    private final String id;
    private String name;
    private int credits;
    private int capacity;
    private final LinkedList<String> prerequisites = new LinkedList<>();
    private final List<GradingComponent> components = new ArrayList<>();

    private final LinkedList<Student> enrolled = new LinkedList<>();
    private final PriorityQueue<QueueEntry> priorityQueue = new PriorityQueue<>();
    private final Queue<QueueEntry> waitlist = new LinkedList<>();
    private boolean rosterLoaded;

    // seat counts used when the roster isn't loaded
    private int enrolledCount;
    private int priorityCount;
    private int waitlistCount;

    public Course(String id, String name, int credits, int capacity) {
        if (!Validators.isCourseId(id)) {
            throw new ValidationException(
                    "Course ID must be 3 uppercase letters followed by 4 digits (e.g. CMP1001).");
        }
        this.id = id;
        setName(name);
        setCredits(credits);
        setCapacity(capacity);
    }

    // details

    public String getId() { return id; }
    public String getName() { return name; }
    public int getCredits() { return credits; }
    public int getCapacity() { return capacity; }

    public final void setName(String name) {
        if (!Validators.isCourseName(name)) {
            throw new ValidationException("Course name must start with a capital letter "
                    + "(letters, digits, spaces and & : ( ) , ' - allowed).");
        }
        this.name = name;
    }

    public final void setCredits(int credits) {
        if (credits < 0) {
            throw new ValidationException("Credits can't be negative.");
        }
        this.credits = credits;
    }

    public final void setCapacity(int capacity) {
        if (capacity <= 0) {
            throw new ValidationException("Capacity must be at least 1.");
        }
        if (rosterLoaded && capacity < enrolled.size()) {
            throw new ValidationException("Capacity can't be lower than the "
                    + enrolled.size() + " students already enrolled.");
        }
        this.capacity = capacity;
    }

    public List<String> getPrerequisites() {
        return Collections.unmodifiableList(prerequisites);
    }

    public void setPrerequisites(List<String> ids) {
        Set<String> seen = new HashSet<>();
        for (String p : ids) {
            if (!Validators.isCourseId(p)) {
                throw new ValidationException("\"" + p + "\" is not a valid course ID.");
            }
            if (p.equals(id)) {
                throw new ValidationException("A course can't be its own prerequisite.");
            }
            if (!seen.add(p)) {
                throw new ValidationException(p + " is listed twice as a prerequisite.");
            }
        }
        prerequisites.clear();
        prerequisites.addAll(ids);
    }

    public String getPrerequisitesText() {
        return prerequisites.isEmpty() ? "None" : String.join(", ", prerequisites);
    }

    public List<GradingComponent> getComponents() {
        return Collections.unmodifiableList(components);
    }

    // weights must add up to 100
    public void setComponents(List<GradingComponent> list) {
        if (list.isEmpty()) {
            throw new ValidationException("Add at least one grading component.");
        }
        Set<String> names = new HashSet<>();
        int total = 0;
        for (GradingComponent gc : list) {
            if (!names.add(gc.getName().toLowerCase())) {
                throw new ValidationException("Two components are called \"" + gc.getName() + "\".");
            }
            total += gc.getWeight();
        }
        if (total != 100) {
            throw new ValidationException("Component weights must add up to exactly 100% (currently " + total + "%).");
        }
        restoreComponents(list);
    }

    // used when loading from the database (already checked when saved)
    public void restoreComponents(List<GradingComponent> list) {
        components.clear();
        components.addAll(list);
    }

    // weighted final percentage from one score per component
    public double finalPercentage(List<Double> scores) {
        if (scores.size() != components.size()) {
            throw new ValidationException("Expected " + components.size() + " scores.");
        }
        double total = 0;
        for (int i = 0; i < scores.size(); i++) {
            double s = scores.get(i);
            if (s < 0 || s > 100) {
                throw new ValidationException("Scores must be between 0 and 100.");
            }
            total += s * components.get(i).getWeight() / 100.0;
        }
        return Math.round(total * 100.0) / 100.0;
    }

    // roster

    // fills the lists and queues from the database
    public void loadRoster(List<Student> enrolledStudents, List<QueueEntry> priority, List<QueueEntry> waiting) {
        enrolled.clear();
        priorityQueue.clear();
        waitlist.clear();
        enrolled.addAll(enrolledStudents);
        priorityQueue.addAll(priority);
        waitlist.addAll(waiting);
        rosterLoaded = true;
    }

    public boolean hasSeat() {
        return getEnrolledCount() < capacity;
    }

    // true if the student is enrolled or waiting
    public boolean isRegistered(String studentId) {
        return statusOf(studentId) != null;
    }

    // where the student is in this course, or null
    public EnrollmentStatus statusOf(String studentId) {
        for (Student s : enrolled) {
            if (s.getId().equals(studentId)) {
                return EnrollmentStatus.ENROLLED;
            }
        }
        for (QueueEntry q : priorityQueue) {
            if (q.student().getId().equals(studentId)) {
                return EnrollmentStatus.PRIORITY;
            }
        }
        for (QueueEntry q : waitlist) {
            if (q.student().getId().equals(studentId)) {
                return EnrollmentStatus.WAITLISTED;
            }
        }
        return null;
    }

    // gives a seat if free, otherwise adds to the priority queue or waitlist
    public EnrollmentStatus admit(QueueEntry request, boolean priority) {
        requireRoster();
        if (isRegistered(request.student().getId())) {
            throw new ValidationException(request.student().getName() + " is already in " + id + ".");
        }
        if (hasSeat()) {
            enrolled.add(request.student());
            return EnrollmentStatus.ENROLLED;
        }
        if (priority) {
            priorityQueue.add(request);
            return EnrollmentStatus.PRIORITY;
        }
        waitlist.add(request);
        return EnrollmentStatus.WAITLISTED;
    }

    // removes the student and returns where they were
    public EnrollmentStatus remove(String studentId) {
        requireRoster();
        EnrollmentStatus status = statusOf(studentId);
        if (status == EnrollmentStatus.ENROLLED) {
            enrolled.removeIf(s -> s.getId().equals(studentId));
        } else if (status == EnrollmentStatus.PRIORITY) {
            priorityQueue.removeIf(q -> q.student().getId().equals(studentId));
        } else if (status == EnrollmentStatus.WAITLISTED) {
            waitlist.removeIf(q -> q.student().getId().equals(studentId));
        }
        return status;
    }

    // fills a free seat: priority queue first, then waitlist
    public QueueEntry promoteNext() {
        requireRoster();
        if (!hasSeat()) {
            return null;
        }
        QueueEntry next = !priorityQueue.isEmpty() ? priorityQueue.poll() : waitlist.poll();
        if (next != null) {
            enrolled.add(next.student());
        }
        return next;
    }

    // returns a copy so the list can't be changed from outside
    public List<Student> getEnrolled() {
        return new ArrayList<>(enrolled);
    }

    // PriorityQueue isn't sorted when looped over, so sort a copy
    public List<QueueEntry> getPriorityQueueInOrder() {
        List<QueueEntry> copy = new ArrayList<>(priorityQueue);
        Collections.sort(copy);
        return copy;
    }

    // waitlist front to back
    public List<QueueEntry> getWaitlistInOrder() {
        return new ArrayList<>(waitlist);
    }

    // position in its queue (1 = next), or 0
    public int positionOf(String studentId) {
        EnrollmentStatus status = statusOf(studentId);
        List<QueueEntry> queue = status == EnrollmentStatus.PRIORITY ? getPriorityQueueInOrder()
                : status == EnrollmentStatus.WAITLISTED ? getWaitlistInOrder() : List.of();
        for (int i = 0; i < queue.size(); i++) {
            if (queue.get(i).student().getId().equals(studentId)) {
                return i + 1;
            }
        }
        return 0;
    }

    private void requireRoster() {
        if (!rosterLoaded) {
            throw new IllegalStateException("Load the roster before changing course " + id);
        }
    }

    // counts

    public void setSeatCounts(int enrolledCount, int priorityCount, int waitlistCount) {
        this.enrolledCount = enrolledCount;
        this.priorityCount = priorityCount;
        this.waitlistCount = waitlistCount;
    }

    public int getEnrolledCount() { return rosterLoaded ? enrolled.size() : enrolledCount; }
    public int getPriorityCount() { return rosterLoaded ? priorityQueue.size() : priorityCount; }
    public int getWaitlistCount() { return rosterLoaded ? waitlist.size() : waitlistCount; }

    public int getSeatsLeft() {
        return Math.max(0, capacity - getEnrolledCount());
    }

    @Override
    public String toString() {
        return id + " - " + name;
    }
}
