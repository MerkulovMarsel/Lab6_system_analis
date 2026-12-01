package com.learningplatform.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * Applies the schema from lab3_ddl.sql (a copy lives in resources/schema.sql)
 * on the first start, if the tables do not exist yet. Subsequent starts do
 * not touch the schema: the structure is fully managed by lab 3 DDL.
 */
@Component
@RequiredArgsConstructor
@Slf4j
@Order(1)
public class SchemaInitializer implements CommandLineRunner {

    private final JdbcTemplate jdbcTemplate;

    @Value("${spring.application.name}")
    private String appName;

    @Override
    public void run(String... args) throws Exception {
        Integer tables = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM information_schema.tables "
                        + "WHERE table_schema = 'public' AND table_name IN "
                        + "('roles','users','courses','materials','subscriptions',"
                        + "'subscription_history','reviews','event_log')",
                Integer.class);
        if (tables != null && tables == 8) {
            log.info("DB schema already exists — skipping initialization");
            return;
        }
        String ddl = new String(
                new ClassPathResource("schema.sql").getInputStream().readAllBytes(),
                StandardCharsets.UTF_8);
        for (String stmt : splitStatements(ddl)) {
            jdbcTemplate.execute(stmt);
        }
        log.info("DB schema created from schema.sql (lab3_ddl.sql)");
    }

    /**
     * Splits SQL into statements, respecting string literals and comments:
     * a ";" inside quotes or a comment is not a separator.
     */
    private static java.util.List<String> splitStatements(String sql) {
        java.util.List<String> out = new java.util.ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inString = false;
        boolean inLineComment = false;
        boolean inBlockComment = false;
        char prev = 0;
        for (int i = 0; i < sql.length(); i++) {
            char ch = sql.charAt(i);
            char next = i + 1 < sql.length() ? sql.charAt(i + 1) : 0;
            if (inLineComment) {
                cur.append(ch);
                if (ch == '\n') {
                    inLineComment = false;
                }
            } else if (inBlockComment) {
                cur.append(ch);
                if (ch == '*' && next == '/') {
                    cur.append(next);
                    i++;
                    inBlockComment = false;
                }
            } else if (inString) {
                cur.append(ch);
                if (ch == '\'') {
                    if (next == '\'') {
                        cur.append(next);
                        i++;
                    } else {
                        inString = false;
                    }
                }
            } else if (ch == '\'') {
                inString = true;
                cur.append(ch);
            } else if (ch == '-' && next == '-') {
                inLineComment = true;
                cur.append(ch);
            } else if (ch == '/' && next == '*') {
                inBlockComment = true;
                cur.append(ch);
            } else if (ch == ';') {
                String stmt = cur.toString().trim();
                if (!stmt.isEmpty()) {
                    out.add(stmt);
                }
                cur.setLength(0);
            } else {
                cur.append(ch);
            }
            prev = ch;
        }
        String rest = cur.toString().trim();
        if (!rest.isEmpty()) {
            out.add(rest);
        }
        return out;
    }
}