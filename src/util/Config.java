package util;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

// Reads settings from config.properties
public final class Config {
    private static final String FILE_NAME = "config.properties";
    private static final Properties PROPS = new Properties();
    private static final List<String> SEARCHED = new ArrayList<>();
    private static File loadedFrom;

    static {
        for (File candidate : candidates()) {
            SEARCHED.add(candidate.getAbsolutePath());
            if (candidate.isFile()) {
                try (InputStream in = new FileInputStream(candidate)) {
                    PROPS.load(in);
                    loadedFrom = candidate;
                    break;
                } catch (IOException e) {
                    // try the next location
                }
            }
        }
    }

    private Config() { }

    private static List<File> candidates() {
        List<File> list = new ArrayList<>();
        list.add(new File(System.getProperty("user.dir"), FILE_NAME));
        try {
            File codeDir = new File(Config.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            File dir = codeDir;
            for (int i = 0; i < 4 && dir != null; i++) { // look in parent folders too
                list.add(new File(dir, FILE_NAME));
                dir = dir.getParentFile();
            }
        } catch (URISyntaxException | SecurityException | NullPointerException e) {
        }
        return list;
    }

    // folder where config.properties was found
    public static File folder() {
        if (loadedFrom != null && loadedFrom.getAbsoluteFile().getParentFile() != null) {
            return loadedFrom.getAbsoluteFile().getParentFile();
        }
        return new File(System.getProperty("user.dir"));
    }

    public static boolean isLoaded() {
        return loadedFrom != null;
    }

    // folders searched, for the error message
    public static String searchedLocations() {
        return String.join("\n", SEARCHED);
    }

    public static String get(String key, String defaultValue) {
        String value = PROPS.getProperty(key);
        return (value == null || value.isBlank()) ? defaultValue : value.trim();
    }

    public static boolean getBoolean(String key, boolean defaultValue) {
        String value = PROPS.getProperty(key);
        return value == null ? defaultValue : Boolean.parseBoolean(value.trim());
    }
}
