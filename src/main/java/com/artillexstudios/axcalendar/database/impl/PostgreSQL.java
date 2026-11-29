package com.artillexstudios.axcalendar.database.impl;

public class PostgreSQL extends Pooled {

    @Override
    public String getType() {
        return "PostgreSQL";
    }

    @Override
    protected String driverClassName() {
        return "org.postgresql.Driver";
    }

    @Override
    protected String jdbcScheme() {
        return "postgresql";
    }
}
