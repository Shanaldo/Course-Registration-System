package app;

import java.io.Console;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import model.ValidationException;
import service.ServiceException;

// Input and output helpers used by all the menus
final class ConsoleIO {
    private static final Scanner IN = new Scanner(System.in);
    static final String CANCEL_WORD = "cancel";

    // spacing: keeps one blank line between messages and prompts

    private static final SpacingStream OUT = new SpacingStream(System.out);

    // call once at start-up
    static void install() {
        System.setOut(OUT);
    }

    // leaves exactly one blank line
    static void gap() {
        while (OUT.trailingNewlines() < 2) {
            System.out.println();
        }
    }

    // normal message
    static void say(String message) {
        gap();
        System.out.println(message);
    }

    // error message, with a blank line before and after
    static void problem(String message) {
        gap();
        System.out.println(message);
        gap();
    }

    // counts the line breaks at the end of the output
    private static final class SpacingStream extends PrintStream {
        private int trailingNewlines = 2;

        SpacingStream(PrintStream original) {
            super(original, true);
        }

        int trailingNewlines() {
            return trailingNewlines;
        }

        // pressing Enter moves to a new line
        void userPressedEnter() {
            trailingNewlines = 1;
        }

        @Override
        public void write(int b) {
            track(b);
            super.write(b);
        }

        @Override
        public void write(byte[] buf, int off, int len) {
            for (int i = off; i < off + len; i++) {
                track(buf[i]);
            }
            super.write(buf, off, len);
        }

        private void track(int b) {
            if (b == '\n') {
                trailingNewlines++;
            } else if (b != '\r') {
                trailingNewlines = 0;
            }
        }
    }

    private ConsoleIO() { }

    // reads a line; "cancel" stops the current action
    static String line(String prompt) {
        return checkCancel(rawLine(prompt));
    }

    // reads a line without checking for "cancel"
    private static String rawLine(String prompt) {
        System.out.print(prompt);
        if (!IN.hasNextLine()) {
            System.out.println();
            System.exit(0); // input closed
        }
        String input = IN.nextLine().trim();
        OUT.userPressedEnter();
        return input;
    }

    private static String checkCancel(String input) {
        if (input.equalsIgnoreCase(CANCEL_WORD)) {
            throw new CancelledException();
        }
        return input;
    }

    // reads a menu number
    static int menuChoice(String prompt) {
        while (true) {
            String s = rawLine(prompt);
            try {
                return Integer.parseInt(s);
            } catch (NumberFormatException e) {
                problem("Please enter one of the numbers shown (0 goes back).");
            }
        }
    }

    // hides the password when the terminal allows it
    static String password(String prompt) {
        Console console = System.console();
        if (console != null) {
            char[] chars = console.readPassword(prompt);
            OUT.userPressedEnter();
            return checkCancel(chars == null ? "" : new String(chars).trim());
        }
        return line(prompt); // some consoles can't hide input
    }

    // asks until a whole number is entered
    static int integer(String prompt) {
        while (true) {
            String s = line(prompt);
            try {
                return Integer.parseInt(s);
            } catch (NumberFormatException e) {
                problem("Please enter a whole number.");
            }
        }
    }

    // asks until a number in range is entered
    static double number(String prompt, double min, double max) {
        while (true) {
            String s = line(prompt);
            try {
                double d = Double.parseDouble(s);
                if (d >= min && d <= max) {
                    return d;
                }
            } catch (NumberFormatException e) {
            }
            problem("Please enter a number from " + (int) min + " to " + (int) max + ".");
        }
    }

    static boolean yes(String prompt) {
        String s = line(prompt + " (yes/no): ").toLowerCase();
        return s.equals("yes") || s.equals("y");
    }

    // runs an action and prints any error instead of crashing
    static boolean attempt(Runnable action) {
        try {
            action.run();
            return true;
        } catch (ServiceException e) {
            problem("Error: " + e.getMessage());
            return false;
        } catch (ValidationException e) {
            problem("Error: " + e.getMessage());
            return false;
        } catch (CancelledException e) {
            problem("Cancelled - nothing was saved.");
            return false;
        }
    }

    // prints a menu in a box
    static void box(String title, String... options) {
        int width = title.length();
        for (String o : options) {
            width = Math.max(width, o.length());
        }
        width += 4;
        String border = "+" + "-".repeat(width) + "+";
        gap();
        System.out.println(border);
        int left = (width - title.length()) / 2;
        System.out.println("|" + " ".repeat(left) + title + " ".repeat(width - left - title.length()) + "|");
        System.out.println(border);
        for (String o : options) {
            System.out.println("| " + o + " ".repeat(width - o.length() - 1) + "|");
        }
        System.out.println(border);
        System.out.println("  (Type \"" + CANCEL_WORD + "\" at any prompt to stop and go back.)");
    }

    static void heading(String title) {
        gap();
        System.out.println("=== " + title + " ===");
    }

    // prints rows as a table
    static void table(String[] headers, List<String[]> rows) {
        if (rows.isEmpty()) {
            System.out.println("  (none)");
            return;
        }
        int[] widths = new int[headers.length];
        for (int i = 0; i < headers.length; i++) {
            widths[i] = headers[i].length();
        }
        for (String[] row : rows) {
            for (int i = 0; i < headers.length; i++) {
                widths[i] = Math.max(widths[i], row[i] == null ? 0 : row[i].length());
            }
        }
        StringBuilder format = new StringBuilder("  ");
        StringBuilder rule = new StringBuilder("  ");
        for (int i = 0; i < widths.length; i++) {
            // no padding on the last column
            format.append(i == widths.length - 1 ? "%s" : "%-" + widths[i] + "s  ");
            rule.append("-".repeat(widths[i])).append("  ");
        }
        String fmt = format.toString().stripTrailing() + "%n";
        System.out.printf(fmt, (Object[]) headers);
        System.out.println(rule.toString().stripTrailing());
        for (String[] row : rows) {
            String[] cells = new String[headers.length];
            for (int i = 0; i < headers.length; i++) {
                cells[i] = row[i] == null ? "" : row[i];
            }
            System.out.printf(fmt, (Object[]) cells);
        }
    }

    // empty list for table rows
    static List<String[]> rows() {
        return new ArrayList<>();
    }
}
