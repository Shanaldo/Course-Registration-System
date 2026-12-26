package util;

// Input format rules
public final class Validators {
    private Validators() { }

    public static boolean isStudentId(String s) {
        return s != null && s.matches("\\d{7}");
    }

    // first and last name, each capitalised
    public static boolean isPersonName(String s) {
        return s != null && s.matches("[A-Z][a-zA-Z'-]+( [A-Z][a-zA-Z'-]+)+");
    }

    public static boolean isEmail(String s) {
        return s != null && s.matches("^[\\w.+-]+@[\\w-]+(\\.[\\w-]+)*\\.[A-Za-z]{2,}$");
    }

    // 3 capital letters then 4 digits, like CMP1001
    public static boolean isCourseId(String s) {
        return s != null && s.matches("[A-Z]{3}\\d{4}");
    }

    // starts with a capital letter
    public static boolean isCourseName(String s) {
        return s != null && s.length() <= 100 && s.matches("[A-Z][A-Za-z0-9 &:(),'-]*");
    }

    // 3-30 characters, starts with a letter, no spaces
    public static boolean isAdminUsername(String s) {
        return s != null && s.matches("[A-Za-z][A-Za-z0-9._-]{2,29}");
    }
}
