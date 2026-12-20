package com.cartpool;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

@Component
public class ProviderLimits {
    private final JdbcTemplate db;

    public ProviderLimits(JdbcTemplate db) { this.db = db; }

    // Reserve both counters before network I/O. Failed requests also consume capacity.
    @Transactional
    public boolean reserve(String service, UUID user, int userLimit, int totalLimit) {
        if (increment(service, user.toString(), userLimit) && increment(service, "all", totalLimit))
            return true;
        TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
        return false;
    }

    private boolean increment(String service, String scope, int limit) {
        return db.update("""
                INSERT INTO provider_usage(service,usage_day,scope,attempts)
                VALUES (?,(now() AT TIME ZONE 'UTC')::date,?,1)
                ON CONFLICT (service,usage_day,scope) DO UPDATE SET attempts=provider_usage.attempts+1
                WHERE provider_usage.attempts < ?
                """,service,scope,limit)==1;
    }
}
