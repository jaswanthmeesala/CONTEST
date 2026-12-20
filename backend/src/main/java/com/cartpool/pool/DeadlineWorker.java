package com.cartpool.pool;

import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
@ConditionalOnProperty(name = "cartpool.scheduler.enabled", matchIfMissing = true)
class DeadlineWorker {
    private static final Logger log = LoggerFactory.getLogger(DeadlineWorker.class);
    private final JdbcTemplate db;
    private final PoolService pools;

    DeadlineWorker(JdbcTemplate db, PoolService pools) {
        this.db = db;
        this.pools = pools;
    }

    @Scheduled(fixedDelay = 5000)
    void closeDuePools() {
        var due = db.queryForList("""
                SELECT id FROM order_pool WHERE status='OPEN' AND deadline <= now()
                ORDER BY deadline, id LIMIT 100
                """, UUID.class);
        for (var id : due) {
            try {
                pools.closeIfDue(id);
            } catch (RuntimeException failure) {
                log.error("Cannot close pool {}, will retry", id, failure);
            }
        }
    }
}
