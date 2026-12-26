package model;

// One weighted part of a grade, like Final Exam 60%
public class GradingComponent {
    private final int id;
    private final String name;
    private final int weight; // percentage 0-100

    public GradingComponent(int id, String name, int weight) {
        if (name == null || name.isBlank()) {
            throw new ValidationException("Every grading component needs a name.");
        }
        if (weight < 0 || weight > 100) {
            throw new ValidationException("Component weights must be between 0 and 100.");
        }
        this.id = id;
        this.name = name.trim();
        this.weight = weight;
    }

    public GradingComponent(String name, int weight) {
        this(0, name, weight);
    }

    public int getId() { return id; }
    public String getName() { return name; }
    public int getWeight() { return weight; }

    @Override
    public String toString() {
        return name + " (" + weight + "%)";
    }
}
