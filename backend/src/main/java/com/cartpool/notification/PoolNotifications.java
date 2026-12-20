package com.cartpool.notification;

import java.net.URI;
import java.security.Principal;
import java.util.*;
import java.sql.ResultSet;
import java.sql.SQLException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
public class PoolNotifications {
    private final JdbcTemplate db;
    private final String origin;
    private final boolean enabled;
    private final boolean hosted;

    PoolNotifications(JdbcTemplate db, @Value("${cartpool.web-url:http://localhost:5176}") String origin,
                      @Value("${cartpool.mail.enabled:false}") boolean enabled,
                      @Value("${cartpool.mail.provider:smtp}") String provider) {
        this.db=db;
        this.enabled=enabled;
        this.hosted="brevo".equals(provider);
        var uri=URI.create(origin);
        if(uri.getHost()==null || uri.getUserInfo()!=null || uri.getQuery()!=null || uri.getFragment()!=null
                || !("https".equals(uri.getScheme()) || ("http".equals(uri.getScheme()) &&
                    Set.of("localhost","127.0.0.1").contains(uri.getHost()))))
            throw new IllegalArgumentException("Invalid CartPool web URL");
        this.origin=origin.replaceFirst("/$","");
    }

    boolean hosted() { return hosted; }

    record Settings(boolean available,boolean linked,boolean subscribed) {}
    record Preference(@jakarta.validation.constraints.NotNull Boolean subscribed) {}

    @GetMapping("/api/notifications/email")
    Settings settings(Principal actor) {
        return db.queryForObject("SELECT google_subject IS NOT NULL,order_emails FROM account WHERE user_id=?",
                (rs,i)->new Settings(enabled && hosted,rs.getBoolean(1),rs.getBoolean(2)),
                UUID.fromString(actor.getName()));
    }

    @PutMapping("/api/notifications/email")
    Settings change(Principal actor,@jakarta.validation.Valid @RequestBody Preference input) {
        if(input.subscribed() && !(enabled && hosted)) throw new IllegalStateException();
        int updated=db.update("""
                UPDATE account SET order_emails=? WHERE user_id=? AND (NOT ? OR google_subject IS NOT NULL)
                """,input.subscribed(),UUID.fromString(actor.getName()),input.subscribed());
        if(updated!=1) throw new IllegalStateException();
        return settings(actor);
    }

    // Called inside the pool transaction. Preview rows cannot be delivered later.
    public void enqueue(UUID pool,UUID community) {
        db.update("""
                INSERT INTO pool_notification(pool_id,user_id,state)
                SELECT ?,m.user_id,CASE WHEN ? AND (NOT ? OR (a.google_subject IS NOT NULL AND a.order_emails))
                    THEN 'QUEUED' ELSE 'PREVIEW' END
                FROM community_member m JOIN account a USING(user_id)
                WHERE m.community_id=? ON CONFLICT DO NOTHING
                """,pool,enabled,hosted,community);
    }

    private static final String SELECT = """
            SELECT p.id,p.community_id,p.restaurant,c.name,p.deadline,p.fee_paise,
                   jsonb_array_length(p.offers::jsonb) offer_count,n.state
            FROM pool_notification n JOIN order_pool p ON p.id=n.pool_id
            JOIN community c ON p.community_id=c.id
            JOIN community_member m ON m.community_id=c.id AND m.user_id=n.user_id
            WHERE n.user_id=?
            """;

    private PoolNotice map(ResultSet rs,int row) throws SQLException {
        UUID community=rs.getObject("community_id",UUID.class);
        UUID pool=rs.getObject("id",UUID.class);
        return new PoolNotice(community,pool,rs.getString("name"),rs.getString("restaurant"),
                rs.getTimestamp("deadline").toInstant(),rs.getLong("fee_paise"),rs.getInt("offer_count"),
                rs.getString("state"),origin+"/?community="+community+"&pool="+pool);
    }

    Optional<PoolNotice> find(UUID user,UUID pool) {
        return db.query(SELECT+" AND p.id=? AND p.status='OPEN' AND p.deadline>clock_timestamp()"
                +" AND (NOT ? OR EXISTS (SELECT 1 FROM account a WHERE a.user_id=n.user_id AND a.order_emails AND a.google_subject IS NOT NULL))",
                this::map,user,pool,hosted).stream().findFirst();
    }

    @GetMapping("/api/notifications")
    List<PoolNotice> inbox(Principal actor) {
        return db.query(SELECT+" ORDER BY n.created_at DESC LIMIT 40",this::map,UUID.fromString(actor.getName()));
    }
}
