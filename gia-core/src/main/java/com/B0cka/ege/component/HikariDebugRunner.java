package com.B0cka.ege.component;

import com.zaxxer.hikari.HikariDataSource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;

@Slf4j
@Component
@RequiredArgsConstructor
public class HikariDebugRunner implements CommandLineRunner {

    private final DataSource dataSource;

    @Override
    public void run(String... args) {
        if (dataSource instanceof HikariDataSource hikari) {
            log.info("HIKARI jdbcUrl={}", hikari.getJdbcUrl());
            log.info("HIKARI username={}", hikari.getUsername());
            log.info("HIKARI password={}", hikari.getPassword());
        } else {
            log.info("DataSource class={}", dataSource.getClass().getName());
        }
    }
}