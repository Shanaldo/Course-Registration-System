package db;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import service.ServiceException;
import util.Config;

// Opens MySQL connections and runs blocks of database work.
public final class Database {

    // A piece of database work that returns a result.
    @FunctionalInterface
    public interface Work<T> {
        T run(Connection conn) throws SQLException;
    }

    // A piece of database work with no result.
    @FunctionalInterface
    public interface VoidWork {
        void run(Connection conn) throws SQLException;
    }

    private Database() { }

    public static Connection getConnection() throws SQLException {
        String url = Config.get("db.url", "jdbc:mysql://localhost:3306/course_registration");
        String user = Config.get("db.user", "root");
        String password = Config.get("db.password", "");
        return DriverManager.getConnection(url, user, password);
    }

    // checks the database can be reached
    public static void testConnection() {
        if (!Config.isLoaded()) {
            throw new ServiceException("config.properties was not found. I looked here:\n\n"
                    + Config.searchedLocations()
                    + "\n\nPut config.properties in your project folder (next to README.md).");
        }
        try (Connection conn = getConnection()) {
            conn.isValid(2);
        } catch (SQLException e) {
            throw new ServiceException("Could not connect to MySQL: " + e.getMessage(), e);
        }
    }

    // runs read-only work
    public static <T> T query(Work<T> work) {
        try (Connection conn = getConnection()) {
            return work.run(conn);
        } catch (SQLException e) {
            throw new ServiceException("Database error: " + e.getMessage(), e);
        }
    }

    // runs work in a transaction (all or nothing)
    public static <T> T transaction(Work<T> work) {
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                T result = work.run(conn);
                conn.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new ServiceException("Database error: " + e.getMessage(), e);
        }
    }

    // same as transaction() but with no result
    public static void execute(VoidWork work) {
        transaction(conn -> {
            work.run(conn);
            return null;
        });
    }
}
