package com.artillexstudios.axcalendar.database.impl;

import com.zaxxer.hikari.HikariConfig;
import org.jetbrains.annotations.NotNull;

public class MySQL extends Pooled {

    @Override
    protected String quoteLegacyIdentifier(@NotNull String identifier) {
        return "`" + identifier + "`";
    }

    @Override
    public String getType() {
        return "MySQL";
    }

    @Override
    protected String driverClassName() {
        return "com.mysql.cj.jdbc.Driver";
    }

    @Override
    protected String jdbcScheme() {
        return "mysql";
    }

    @Override
    protected void configure(@NotNull HikariConfig config) {
        config.addDataSourceProperty("cachePrepStmts", "true");
        config.addDataSourceProperty("prepStmtCacheSize", "64");
        config.addDataSourceProperty("useServerPrepStmts", "true");
    }
}
