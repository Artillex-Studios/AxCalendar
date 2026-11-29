package com.artillexstudios.axcalendar.database.impl;

import com.artillexstudios.axcalendar.AxCalendar;
import org.h2.jdbc.JdbcConnection;
import org.jetbrains.annotations.NotNull;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Properties;
import java.util.logging.Level;

public class H2 extends Base {
    private H2Connection connection;

    @Override
    public Connection getConnection() {
        return connection;
    }

    @Override
    protected String quoteLegacyIdentifier(@NotNull String identifier) {
        return "`" + identifier + "`";
    }

    @Override
    public String getType() {
        return "H2";
    }

    @Override
    public void setup() {
        try {
            connection = new H2Connection("jdbc:h2:./" + AxCalendar.getInstance().getDataFolder() + "/data;mode=MySQL", new Properties(), null, null, false);
            connection.setAutoCommit(true);
        } catch (SQLException exception) {
            throw new IllegalStateException("Failed to open the H2 database", exception);
        }

        super.setup();
    }

    @Override
    public void disable() {
        if (connection == null) return;
        try {
            connection.realClose();
        } catch (SQLException exception) {
            AxCalendar.getInstance().getLogger().log(Level.WARNING, "Failed to close the H2 database", exception);
        }
    }

    private static final class H2Connection extends JdbcConnection {

        private H2Connection(String url, Properties properties, String user, Object password, boolean forbidCreation) throws SQLException {
            super(url, properties, user, password, forbidCreation);
        }

        @Override
        public synchronized void close() {
        }

        private synchronized void realClose() throws SQLException {
            super.close();
        }
    }
}
