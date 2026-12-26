package db;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

// Generic interface for the basic database operations (T = object, K = its ID type)
public interface Repository<T, K> {
    T findById(Connection conn, K id) throws SQLException;

    List<T> findAll(Connection conn) throws SQLException;

    void insert(Connection conn, T item) throws SQLException;

    void update(Connection conn, T item) throws SQLException;

    void delete(Connection conn, K id) throws SQLException;
}
