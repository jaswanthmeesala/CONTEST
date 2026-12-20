package com.cartpool;

import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class HealthController {
    private final JdbcTemplate db;
    HealthController(JdbcTemplate db) { this.db=db; }

    @GetMapping("/api/health")
    Map<String,String> health() {
        db.queryForObject("SELECT 1", Integer.class);
        return Map.of("status","ok");
    }
}
