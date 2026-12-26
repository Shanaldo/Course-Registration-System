package util;

import java.util.List;

// Grade scale used for letters, pass/fail and GPA
public final class GradeScale {

    // minimum percentage, letter, GPA points
    private record Band(double min, String letter, double points) { }

    private static final List<Band> BANDS = List.of(
            new Band(90, "A", 4.00),
            new Band(80, "A-", 3.67),
            new Band(75, "B+", 3.33),
            new Band(70, "B", 3.00),
            new Band(65, "B-", 2.67),
            new Band(60, "C+", 2.33),
            new Band(55, "C", 2.00),
            new Band(50, "C-", 1.67),
            new Band(45, "D+", 1.30),
            new Band(40, "D", 1.00),
            new Band(35, "D-", 0.67),
            new Band(30, "E", 0.00),
            new Band(0, "U", 0.00)
    );

    // C (55%) or better passes
    private static final double PASS_MARK = 55;

    private GradeScale() { }

    public static String letterFor(double percentage) {
        for (Band band : BANDS) {
            if (percentage >= band.min()) {
                return band.letter();
            }
        }
        return "U";
    }

    public static boolean isPassing(double percentage) {
        return percentage >= PASS_MARK;
    }

    public static double pointsFor(String letter) {
        for (Band band : BANDS) {
            if (band.letter().equals(letter)) {
                return band.points();
            }
        }
        return 0.0;
    }

    // weighted percentage
    public static double weightedTotal(double[] scores, int[] weights) {
        double total = 0;
        for (int i = 0; i < scores.length; i++) {
            total += scores[i] * weights[i] / 100.0;
        }
        return Math.round(total * 100.0) / 100.0;
    }

    // the scale as text
    public static String describe() {
        StringBuilder sb = new StringBuilder();
        for (Band band : BANDS) {
            sb.append(band.letter()).append(" >= ").append((int) band.min()).append("%   ");
        }
        return sb.toString().trim() + "   (pass = C, 55%)";
    }
}
