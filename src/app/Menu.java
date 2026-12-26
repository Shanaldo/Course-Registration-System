package app;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

// Base class for all menus: runs the loop, subclasses add the options
abstract class Menu {

    // a menu option and the check that must pass before it runs
    private record Option(String label, Runnable action, BooleanSupplier available) { }

    private final List<Option> options = new ArrayList<>();

    // menu heading
    protected abstract String title();

    // text for option 0
    protected String exitLabel() {
        return "Back";
    }

    protected final void option(String label, Runnable action) {
        option(label, action, () -> true);
    }

    protected final void option(String label, Runnable action, BooleanSupplier available) {
        options.add(new Option(label, action, available));
    }

    // runs once when the menu opens (subclasses can override)
    protected void onOpen() {
    }

    // shows the menu until 0 is picked
    public final void run() {
        ConsoleIO.attempt(this::onOpen);
        while (true) {
            ConsoleIO.box(title(), numberedLines());
            int choice = ConsoleIO.menuChoice("Enter your choice: ");
            ConsoleIO.gap();
            if (choice == 0) {
                ConsoleIO.say(exitLabel() + "...");
                return;
            }
            if (choice < 1 || choice > options.size()) {
                ConsoleIO.problem("Invalid choice. Please enter a number from 0 to " + options.size() + ".");
                continue;
            }
            Option chosen = options.get(choice - 1);
            ConsoleIO.attempt(() -> {
                if (chosen.available().getAsBoolean()) {
                    chosen.action().run();
                }
            });
        }
    }

    private String[] numberedLines() {
        boolean twoDigits = options.size() >= 10;
        String[] lines = new String[options.size() + 1];
        for (int i = 0; i < options.size(); i++) {
            String number = String.valueOf(i + 1);
            lines[i] = (twoDigits && number.length() == 1 ? " " : "") + number + ". " + options.get(i).label();
        }
        lines[options.size()] = (twoDigits ? " " : "") + "0. " + exitLabel();
        return lines;
    }
}
