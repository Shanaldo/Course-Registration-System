package db;

import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import service.ServiceException;
import util.Config;

// Starts MySQL if needed and creates the database and tables on start-up
public final class DatabaseSetup {

    // table definitions (parents before children because of foreign keys)
    private static final String[] TABLES = {
            """
            CREATE TABLE IF NOT EXISTS students (
                student_id  CHAR(7)      PRIMARY KEY,
                name        VARCHAR(100) NOT NULL,
                email       VARCHAR(150) NOT NULL UNIQUE,
                created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
            )""",
            """
            CREATE TABLE IF NOT EXISTS users (
                user_id              INT AUTO_INCREMENT PRIMARY KEY,
                username             VARCHAR(50)  NOT NULL UNIQUE,
                password_hash        VARCHAR(255) NOT NULL,
                role                 ENUM('ADMIN','STUDENT') NOT NULL,
                email                VARCHAR(150) NOT NULL,
                admin_level          TINYINT NULL,
                student_id           CHAR(7) NULL UNIQUE,
                must_change_password BOOLEAN NOT NULL DEFAULT FALSE,
                failed_attempts      INT NOT NULL DEFAULT 0,
                locked_until         DATETIME NULL,
                CONSTRAINT fk_users_student FOREIGN KEY (student_id)
                    REFERENCES students(student_id) ON DELETE CASCADE
            )""",
            """
            CREATE TABLE IF NOT EXISTS courses (
                course_id  CHAR(7)      PRIMARY KEY,
                name       VARCHAR(100) NOT NULL,
                credits    INT NOT NULL CHECK (credits >= 0),
                capacity   INT NOT NULL CHECK (capacity > 0)
            )""",
            """
            CREATE TABLE IF NOT EXISTS course_prerequisites (
                course_id        CHAR(7) NOT NULL,
                prerequisite_id  CHAR(7) NOT NULL,
                PRIMARY KEY (course_id, prerequisite_id),
                CONSTRAINT fk_prereq_course FOREIGN KEY (course_id)
                    REFERENCES courses(course_id) ON DELETE CASCADE
            )""",
            """
            CREATE TABLE IF NOT EXISTS grading_components (
                component_id  INT AUTO_INCREMENT PRIMARY KEY,
                course_id     CHAR(7)      NOT NULL,
                name          VARCHAR(100) NOT NULL,
                weight        INT NOT NULL CHECK (weight BETWEEN 0 AND 100),
                CONSTRAINT fk_component_course FOREIGN KEY (course_id)
                    REFERENCES courses(course_id) ON DELETE CASCADE
            )""",
            """
            CREATE TABLE IF NOT EXISTS enrollments (
                enrollment_id    INT AUTO_INCREMENT PRIMARY KEY,
                student_id       CHAR(7) NOT NULL,
                course_id        CHAR(7) NOT NULL,
                status           ENUM('ENROLLED','PRIORITY','WAITLISTED','COMPLETED','FAILED','DROPPED') NOT NULL,
                requested_at     TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                final_percentage DECIMAL(5,2) NULL,
                letter_grade     VARCHAR(2)   NULL,
                updated_at       TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                CONSTRAINT fk_enrollment_student FOREIGN KEY (student_id)
                    REFERENCES students(student_id) ON DELETE CASCADE,
                CONSTRAINT fk_enrollment_course FOREIGN KEY (course_id)
                    REFERENCES courses(course_id) ON DELETE CASCADE,
                INDEX idx_course_status (course_id, status, requested_at),
                INDEX idx_student (student_id)
            )""",
            """
            CREATE TABLE IF NOT EXISTS archived_courses (
                archive_id     INT AUTO_INCREMENT PRIMARY KEY,
                course_id      CHAR(7)      NOT NULL,
                name           VARCHAR(100) NOT NULL,
                credits        INT NOT NULL,
                capacity       INT NOT NULL,
                prerequisites  VARCHAR(500) NULL,
                grading        VARCHAR(500) NULL,
                archived_at    TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                archived_by    VARCHAR(50)  NULL
            )""",
            """
            CREATE TABLE IF NOT EXISTS archived_enrollments (
                archived_enrollment_id INT AUTO_INCREMENT PRIMARY KEY,
                archive_id       INT NOT NULL,
                student_id       CHAR(7) NOT NULL,
                course_id        CHAR(7) NOT NULL,
                course_name      VARCHAR(100) NOT NULL,
                credits          INT NOT NULL,
                status           ENUM('ENROLLED','PRIORITY','WAITLISTED','COMPLETED','FAILED','DROPPED') NOT NULL,
                requested_at     TIMESTAMP(3) NULL,
                final_percentage DECIMAL(5,2) NULL,
                letter_grade     VARCHAR(2)   NULL,
                updated_at       TIMESTAMP NULL,
                CONSTRAINT fk_archived_course FOREIGN KEY (archive_id)
                    REFERENCES archived_courses(archive_id) ON DELETE CASCADE,
                CONSTRAINT fk_archived_student FOREIGN KEY (student_id)
                    REFERENCES students(student_id) ON DELETE CASCADE,
                INDEX idx_archived_student (student_id)
            )""",
            """
            CREATE TABLE IF NOT EXISTS notifications (
                notification_id INT AUTO_INCREMENT PRIMARY KEY,
                student_id      CHAR(7) NOT NULL,
                message         VARCHAR(500) NOT NULL,
                created_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                seen            BOOLEAN NOT NULL DEFAULT FALSE,
                CONSTRAINT fk_notification_student FOREIGN KEY (student_id)
                    REFERENCES students(student_id) ON DELETE CASCADE,
                INDEX idx_notification_student (student_id, seen)
            )""",
            """
            CREATE TABLE IF NOT EXISTS password_resets (
                reset_id    INT AUTO_INCREMENT PRIMARY KEY,
                user_id     INT NOT NULL,
                code_hash   VARCHAR(255) NOT NULL,
                expires_at  DATETIME NOT NULL,
                attempts    INT NOT NULL DEFAULT 0,
                used        BOOLEAN NOT NULL DEFAULT FALSE,
                CONSTRAINT fk_reset_user FOREIGN KEY (user_id)
                    REFERENCES users(user_id) ON DELETE CASCADE
            )"""
    };

    // jdbc:mysql://host:port/databaseName?options
    private static final Pattern URL = Pattern.compile("^(jdbc:mysql://[^/?]+)/([^/?]*)(\\?.*)?$");

    private DatabaseSetup() { }

    // makes sure the server is up and the database and tables exist
    public static void run() {
        if (!Config.isLoaded()) {
            throw new ServiceException("config.properties was not found. I looked here:\n\n"
                    + Config.searchedLocations()
                    + "\n\nPut config.properties in your project folder (next to README.md).");
        }

        String url = Config.get("db.url", "jdbc:mysql://localhost:3306/course_registration");
        Matcher m = URL.matcher(url);
        if (!m.matches() || m.group(2).isEmpty()) {
            throw new ServiceException("db.url in config.properties should look like "
                    + "jdbc:mysql://localhost:3307/course_registration");
        }
        String server = m.group(1);
        String dbName = m.group(2);
        String options = m.group(3) == null ? "" : m.group(3);
        if (!dbName.matches("[A-Za-z0-9_]+")) {
            throw new ServiceException("The database name \"" + dbName
                    + "\" may only use letters, digits and underscores.");
        }
        String user = Config.get("db.user", "root");
        String password = Config.get("db.password", "");

        // 1. make sure MySQL is running
        String hostPort = server.substring("jdbc:mysql://".length());
        ensureServerRunning(hostPort);

        // 2. connect to the server and create the database
        System.out.println("Connecting to MySQL at " + hostPort + " ...");
        // MySQL may need a few seconds after starting, so retry
        for (int attempt = 1; ; attempt++) {
            try (Connection conn = DriverManager.getConnection(server + "/" + options, user, password);
                 Statement st = conn.createStatement()) {
                st.executeUpdate("CREATE DATABASE IF NOT EXISTS `" + dbName + "`");
                break;
            } catch (SQLException e) {
                boolean stillStarting = e.getMessage() != null
                        && e.getMessage().contains("Communications link failure");
                if (!stillStarting || attempt >= 5) {
                    throw new ServiceException(explain(e, server));
                }
                pause(2000);
            }
        }

        // 3. create any missing tables
        try (Connection conn = Database.getConnection(); Statement st = conn.createStatement()) {
            for (String sql : TABLES) {
                st.executeUpdate(sql);
            }
            upgradeOldDatabase(conn, dbName);
        } catch (SQLException e) {
            throw new ServiceException("Could not create the tables: " + e.getMessage(), e);
        }
        System.out.println("Database \"" + dbName + "\" is ready.");
    }

    // updates databases created before a design change
    private static void upgradeOldDatabase(Connection conn, String dbName) throws SQLException {
        // prerequisites can now be created later, so drop this foreign key
        try (var ps = conn.prepareStatement("""
                SELECT COUNT(*) FROM information_schema.TABLE_CONSTRAINTS
                WHERE CONSTRAINT_SCHEMA = ? AND TABLE_NAME = 'course_prerequisites'
                  AND CONSTRAINT_NAME = 'fk_prereq_required' AND CONSTRAINT_TYPE = 'FOREIGN KEY'
                """)) {
            ps.setString(1, dbName);
            try (var rs = ps.executeQuery()) {
                rs.next();
                if (rs.getInt(1) > 0) {
                    try (Statement st = conn.createStatement()) {
                        st.executeUpdate("ALTER TABLE course_prerequisites DROP FOREIGN KEY fk_prereq_required");
                    }
                    System.out.println("Database updated: prerequisites can now be created after the course.");
                }
            }
        }
    }

    private static final int START_TIMEOUT_SECONDS = 30;

    // starts USBWebserver if nothing is listening on the MySQL port
    private static void ensureServerRunning(String hostPort) {
        String host = hostPort.contains(":") ? hostPort.substring(0, hostPort.indexOf(':')) : hostPort;
        int port = hostPort.contains(":") ? Integer.parseInt(hostPort.substring(hostPort.indexOf(':') + 1)) : 3306;
        if (isListening(host, port)) {
            return;
        }

        File exe = findUsbWebserver();
        if (exe == null) {
            throw new ServiceException("MySQL isn't running on " + hostPort + " and USBWebserver wasn't found.\n"
                    + "Either start your MySQL server yourself, or put the \"USBWebserver v8.6\" folder in "
                    + Config.folder().getAbsolutePath());
        }

        System.out.println("MySQL isn't running. Starting USBWebserver ...");
        try {
            new ProcessBuilder(exe.getAbsolutePath()).directory(exe.getParentFile()).start();
        } catch (IOException e) {
            throw new ServiceException("Could not start USBWebserver (" + exe + "): " + e.getMessage(), e);
        }

        System.out.print("Waiting for MySQL");
        for (int i = 0; i < START_TIMEOUT_SECONDS; i++) {
            if (isListening(host, port)) {
                System.out.println(" ready.");
                return;
            }
            System.out.print(".");
            pause(1000);
        }
        System.out.println();
        throw new ServiceException("USBWebserver started, but MySQL didn't start on port " + port + " within "
                + START_TIMEOUT_SECONDS + " seconds.\nCheck the USBWebserver window: MySQL should be running, "
                + "on the same port as db.url in config.properties.");
    }

    private static void pause(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // true if something is listening on host:port
    private static boolean isListening(String host, int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), 500);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    // finds usbwebserver*.exe in the project folder (or mysql.startExe in config)
    private static File findUsbWebserver() {
        String configured = Config.get("mysql.startExe", null);
        if (configured != null) {
            File f = new File(configured);
            if (!f.isAbsolute()) {
                f = new File(Config.folder(), configured);
            }
            return f.isFile() ? f : null;
        }
        File[] folders = Config.folder().listFiles(f -> f.isDirectory()
                && f.getName().toLowerCase().startsWith("usbwebserver"));
        if (folders == null) {
            return null;
        }
        for (File folder : folders) {
            File[] exes = folder.listFiles(f -> f.isFile()
                    && f.getName().toLowerCase().startsWith("usbwebserver")
                    && f.getName().toLowerCase().endsWith(".exe"));
            if (exes != null && exes.length > 0) {
                return exes[0];
            }
        }
        return null;
    }

    // turns common connection errors into a readable message
    private static String explain(SQLException e, String server) {
        String msg = e.getMessage() == null ? "" : e.getMessage();
        String where = server.substring("jdbc:mysql://".length());
        if (msg.contains("No suitable driver")) {
            return "The MySQL Connector/J jar is missing. Put mysql-connector-j-8.0.33.jar in the lib folder.";
        }
        if (msg.contains("Access denied")) {
            return "MySQL refused the username/password. Check db.user and db.password in config.properties.\n"
                    + "(USBWebserver's default is root / usbw.)";
        }
        if (msg.contains("Communications link failure") || msg.contains("Connection refused")) {
            return "Can't reach the MySQL server at " + where + ".\n"
                    + "Start USBWebserver (make sure MySQL is running), then run the program again.\n"
                    + "If it is running, check the port in USBWebserver's settings matches db.url "
                    + "(USBWebserver usually uses 3307).";
        }
        return "Could not connect to MySQL at " + where + ": " + msg;
    }
}
