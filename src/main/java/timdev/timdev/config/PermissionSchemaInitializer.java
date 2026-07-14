package timdev.timdev.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class PermissionSchemaInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PermissionSchemaInitializer.class);

    private final JdbcTemplate jdbcTemplate;

    public PermissionSchemaInitializer(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            jdbcTemplate.execute("ALTER TABLE user_permissions MODIFY permission VARCHAR(100) NOT NULL");
        } catch (Exception ex) {
            log.debug("Skipping user_permissions permission column update: {}", ex.getMessage());
        }
        modifyColumnIfExists("users", "role", "VARCHAR(50) NOT NULL DEFAULT 'USER'");
        modifyColumnIfExists("users_aud", "role", "VARCHAR(50)");
        dropColumnIfExists("users", "user_type");
        dropColumnIfExists("users", "approval_level");
        dropColumnIfExists("users_aud", "user_type");
        dropColumnIfExists("users_aud", "approval_level");
    }

    private void modifyColumnIfExists(String tableName, String columnName, String definition) {
        try {
            jdbcTemplate.execute("ALTER TABLE " + tableName + " MODIFY " + columnName + " " + definition);
        } catch (Exception ex) {
            log.debug("Skipping {}.{} column update: {}", tableName, columnName, ex.getMessage());
        }
    }

    private void dropColumnIfExists(String tableName, String columnName) {
        try {
            jdbcTemplate.execute("ALTER TABLE " + tableName + " DROP COLUMN " + columnName);
        } catch (Exception ex) {
            log.debug("Skipping {}.{} column drop: {}", tableName, columnName, ex.getMessage());
        }
    }
}
