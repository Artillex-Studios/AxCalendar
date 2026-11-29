package com.artillexstudios.axcalendar.database.impl;

import com.artillexstudios.axcalendar.AxCalendar;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

public class SQLite extends Base {
    private String url;

    @Override
    public Connection getConnection() throws SQLException {
        return DriverManager.getConnection(url);
    }

    @Override
    public String getType() {
        return "SQLite";
    }

    @Override
    public void setup() {
        url = "jdbc:sqlite:" + AxCalendar.getInstance().getDataFolder() + "/data.db?busy_timeout=5000";
        try {
            Class.forName("org.sqlite.JDBC");
            try (Connection connection = getConnection(); Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA journal_mode=WAL");
            }
        } catch (ClassNotFoundException | SQLException exception) {
            throw new IllegalStateException("Failed to open the SQLite database", exception);
        }

        super.setup();
    }

    @Override
    public void disable() {
    }
}
