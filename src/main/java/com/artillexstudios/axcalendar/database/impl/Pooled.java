package com.artillexstudios.axcalendar.database.impl;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.jetbrains.annotations.NotNull;

import java.sql.Connection;
import java.sql.SQLException;

import static com.artillexstudios.axcalendar.AxCalendar.CONFIG;

public abstract class Pooled extends Base {
    private HikariDataSource dataSource;

    protected abstract String driverClassName();

    protected abstract String jdbcScheme();

    protected void configure(@NotNull HikariConfig config) {
    }

    @Override
    public Connection getConnection() throws SQLException {
        return dataSource.getConnection();
    }

    @Override
    public void setup() {
        final HikariConfig config = new HikariConfig();
        config.setPoolName("axcalendar-pool");
        config.setMaximumPoolSize(Math.max(1, CONFIG.getInt("database.pool.maximum-pool-size", 3)));
        config.setMinimumIdle(Math.max(0, Math.min(config.getMaximumPoolSize(), CONFIG.getInt("database.pool.minimum-idle", 1))));
        config.setMaxLifetime(CONFIG.getInt("database.pool.maximum-lifetime", 1800000));
        config.setKeepaliveTime(CONFIG.getInt("database.pool.keepalive-time", 0));
        config.setConnectionTimeout(CONFIG.getInt("database.pool.connection-timeout", 5000));
        config.setDriverClassName(driverClassName());
        config.setJdbcUrl("jdbc:" + jdbcScheme() + "://" + CONFIG.getString("database.address") + ":" + CONFIG.getString("database.port") + "/" + CONFIG.getString("database.database"));
        config.setUsername(CONFIG.getString("database.username"));
        config.setPassword(CONFIG.getString("database.password"));
        configure(config);

        dataSource = new HikariDataSource(config);
        super.setup();
    }

    @Override
    public void disable() {
        if (dataSource != null) dataSource.close();
    }
}
