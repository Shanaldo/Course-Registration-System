package model;

import java.util.List;
import java.util.Stack;

// Undo history kept in a Stack (last in, first out)
public final class RegistrationHistory {
    private final Stack<Enrollment> stack = new Stack<>();

    // pushes registrations oldest first
    public RegistrationHistory(List<Enrollment> oldestFirst) {
        for (Enrollment e : oldestFirst) {
            push(e);
        }
    }

    public void push(Enrollment registration) {
        stack.push(registration);
    }

    // pops the latest registration, or null if empty
    public Enrollment undo() {
        return stack.isEmpty() ? null : stack.pop();
    }

    public Enrollment peek() {
        return stack.isEmpty() ? null : stack.peek();
    }

    public boolean isEmpty() {
        return stack.isEmpty();
    }

    public int size() {
        return stack.size();
    }
}
