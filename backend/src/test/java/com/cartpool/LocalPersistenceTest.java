package com.cartpool;

import java.nio.file.Path;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.*;

class LocalPersistenceTest {
    @Test
    void reopensMigratedDataAndKeepsTemporaryRunsSeparate(@TempDir Path root) throws Exception {
        var local = new LocalDatabase();
        String path = root.resolve("CartPool data").toString();
        UUID id;
        try (var first = local.postgres(path)) {
            var source = local.dataSource(first);
            Flyway.configure().dataSource(source).load().migrate();
            var db = new JdbcTemplate(source);
            for (String setting : new String[]{"fsync","synchronous_commit","full_page_writes"}) {
                assertEquals("on", db.queryForObject("SHOW " + setting, String.class), setting);
            }
            id = db.queryForObject("INSERT INTO community(name) VALUES ('Demo') RETURNING id", UUID.class);
        }
        try (var isolated = local.postgres("")) {
            var db = new JdbcTemplate(local.dataSource(isolated));
            assertNull(db.queryForObject("SELECT to_regclass('community')::text", String.class));
        }
        try (var next = local.postgres(path)) {
            var source = local.dataSource(next);
            assertEquals(0, Flyway.configure().dataSource(source).load().migrate().migrationsExecuted);
            assertEquals("Demo", new JdbcTemplate(source).queryForObject(
                    "SELECT name FROM community WHERE id=?", String.class, id));
        }
    }
}
