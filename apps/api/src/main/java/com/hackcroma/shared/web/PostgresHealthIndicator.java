package com.hackcroma.shared.web;

import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
class PostgresHealthIndicator extends Sonda {

    private final JdbcTemplate jdbc;

    PostgresHealthIndicator(DataSource base) {
        super("DOWN");
        jdbc = new JdbcTemplate(base);
        jdbc.setQueryTimeout(3);
    }

    @Override
    protected void probar() {
        jdbc.queryForObject("SELECT 1", Integer.class);
    }
}
