package repository;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class DatabaseManager {

    // SQLite connection string for the local project database file.
    private static final String URL = "jdbc:sqlite:university.db";

    // Opens and returns a fresh database connection for each operation.
    public static Connection connect() throws SQLException {
        return DriverManager.getConnection(URL);
    }
}
