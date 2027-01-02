package com.dsavault.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class LocalSchemaMigration {

    private static final Logger log = LoggerFactory.getLogger(LocalSchemaMigration.class);
    private final JdbcTemplate jdbcTemplate;

    public LocalSchemaMigration(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @PostConstruct
    public void ensureImportJobColumns() {
        List<String> statements = List.of(
                "ALTER TABLE import_jobs ADD COLUMN IF NOT EXISTS profile_total_solved INT NOT NULL DEFAULT 0",
                "ALTER TABLE import_jobs ADD COLUMN IF NOT EXISTS problems_imported INT NOT NULL DEFAULT 0",
                "ALTER TABLE import_jobs ADD COLUMN IF NOT EXISTS accepted_submissions INT NOT NULL DEFAULT 0",
                "ALTER TABLE import_jobs ADD COLUMN IF NOT EXISTS java_submissions INT NOT NULL DEFAULT 0",
                "ALTER TABLE import_jobs ADD COLUMN IF NOT EXISTS stage_a_status VARCHAR(30) DEFAULT 'PENDING'",
                "ALTER TABLE import_jobs ADD COLUMN IF NOT EXISTS stage_b_status VARCHAR(30) DEFAULT 'PENDING'",
                "ALTER TABLE import_jobs ADD COLUMN IF NOT EXISTS stage_c_status VARCHAR(30) DEFAULT 'PENDING'",
                "ALTER TABLE import_jobs ADD COLUMN IF NOT EXISTS stage_d_status VARCHAR(30) DEFAULT 'PENDING'",
                "ALTER TABLE import_jobs ADD COLUMN IF NOT EXISTS stage_e_status VARCHAR(30) DEFAULT 'PENDING'",
                "ALTER TABLE import_jobs ADD COLUMN IF NOT EXISTS stage_f_status VARCHAR(30) DEFAULT 'PENDING'",
                "ALTER TABLE users ADD COLUMN IF NOT EXISTS gemini_api_key VARCHAR(255)",
                "ALTER TABLE users ADD COLUMN IF NOT EXISTS full_name VARCHAR(120)",
                "ALTER TABLE users ADD COLUMN IF NOT EXISTS username VARCHAR(60)",
                "ALTER TABLE users ADD COLUMN IF NOT EXISTS role VARCHAR(20) NOT NULL DEFAULT 'USER'",
                "ALTER TABLE users ADD COLUMN IF NOT EXISTS account_status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE'",
                "ALTER TABLE users ADD COLUMN IF NOT EXISTS last_login_at TIMESTAMP WITH TIME ZONE",
                "ALTER TABLE users ADD COLUMN IF NOT EXISTS legacy_owner BOOLEAN NOT NULL DEFAULT FALSE",
                "UPDATE users SET full_name = COALESCE(NULLIF(TRIM(display_name), ''), 'Local Vault') WHERE full_name IS NULL",
                "UPDATE users SET username = 'local_vault' WHERE email = 'local@dsavault.local' AND (username IS NULL OR username = '')",
                "UPDATE users SET legacy_owner = TRUE WHERE email = 'local@dsavault.local'",
                "UPDATE users SET username = LOWER(REGEXP_REPLACE(SPLIT_PART(email, '@', 1), '[^a-zA-Z0-9_.-]', '_')) || '_' || SUBSTRING(CAST(id AS VARCHAR), 1, 6) WHERE username IS NULL OR username = ''",
                "UPDATE users SET preferred_ai_model = 'gemini-3.8-flash' WHERE preferred_ai_model IN ('gemini-3.5-pro', 'gemini-3.5-flash', 'gemini-3.5-flash-lite', 'gemini-2.5-flash', 'gemini-2.0-flash')",
                "ALTER TABLE code_analyses ADD COLUMN IF NOT EXISTS input_tokens INT",
                "ALTER TABLE code_analyses ADD COLUMN IF NOT EXISTS output_tokens INT",
                "ALTER TABLE code_analyses ADD COLUMN IF NOT EXISTS total_tokens INT",
                "ALTER TABLE code_analyses ADD COLUMN IF NOT EXISTS is_optimal BOOLEAN"
        );
        for (String sql : statements) {
            try {
                jdbcTemplate.execute(sql);
            } catch (Exception e) {
                log.debug("Schema check skipped ({}): {}", sql, e.getMessage());
            }
        }
    }
}
