package com.cartpool.pool;

import com.cartpool.LocalDatabase;
import com.cartpool.pool.PoolService.Item;
import com.cartpool.pricing.QuoteRequest.Coupon;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(LocalDatabase.class)
@ActiveProfiles("test")
class PoolServiceTest {
    @Autowired JdbcTemplate db;
    @Autowired PoolService service;
    UUID pool;
    UUID organizer;
    UUID friend;
    UUID community;
    final List<Item> items = List.of(new Item("Dosa", 2, 10000));

    @BeforeEach
    void setup() {
        community = db.queryForObject("INSERT INTO community(name) VALUES ('PG') RETURNING id", UUID.class);
        organizer = join("Host");
        friend = join("Guest");
        pool = service.create(community, organizer, "Cafe", Instant.now().plusSeconds(600),
                2000, new Coupon(20, 40000L, 10000L));
    }

    UUID join(String name) {
        UUID user = db.queryForObject("INSERT INTO app_user(display_name) VALUES (?) RETURNING id", UUID.class, name);
        db.update("INSERT INTO community_member(community_id,user_id) VALUES (?,?)", community, user);
        return user;
    }

    void advancePastDeadline() {
        db.update("UPDATE order_pool SET deadline=clock_timestamp()-interval '1 second' WHERE id=?", pool);
    }

    @Test
    void outsiderCannotJoin() {
        UUID outsider = db.queryForObject("INSERT INTO app_user(display_name) VALUES ('Other') RETURNING id", UUID.class);
        assertThrows(SecurityException.class, () -> service.replaceCart(pool, outsider, 25000L, items));
    }

    @Test
    void deadlineRejectsEditsEvenBeforeWorkerRuns() {
        assertFalse(service.closeIfDue(pool));
        advancePastDeadline();
        assertThrows(IllegalStateException.class, () -> service.replaceCart(pool, organizer, 25000L, items));
        assertThrows(IllegalStateException.class, () -> service.leave(pool, organizer));
        new DeadlineWorker(db, service).closeDuePools();
        assertEquals("EXPIRED", db.queryForObject("SELECT status FROM order_pool WHERE id=?", String.class, pool));
    }

    @Test
    void withdrawalRemovesItemsAndLosesDiscount() {
        service.replaceCart(pool, organizer, 25000L, items);
        service.replaceCart(pool, friend, 25000L, items);
        service.leave(pool, friend);
        advancePastDeadline();
        assertTrue(service.closeIfDue(pool));
        assertEquals(1, db.queryForObject("SELECT count(*) FROM cart_item WHERE pool_id=?", Integer.class, pool));
        assertEquals(22000, db.queryForObject("SELECT total_paise FROM pricing_quote WHERE pool_id=?", Long.class, pool));
    }

    @Test
    void concurrentClosersProduceOneReconciledQuote() throws Exception {
        service.replaceCart(pool, organizer, 5000L, List.of(new Item("Tea", 1, 3000)));
        service.replaceCart(pool, organizer, 25000L, items);
        service.replaceCart(pool, friend, 25000L, items);
        advancePastDeadline();
        var barrier = new CyclicBarrier(2);
        Callable<Boolean> close = () -> {
            barrier.await(5, TimeUnit.SECONDS);
            return service.closeIfDue(pool);
        };
        try (var workers = Executors.newFixedThreadPool(2)) {
            var a = workers.submit(close);
            var b = workers.submit(close);
            assertNotEquals(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS));
        }
        assertFalse(service.closeIfDue(pool));
        assertEquals("LOCKED", db.queryForObject("SELECT status FROM order_pool WHERE id=?", String.class, pool));
        assertEquals(34000, db.queryForObject("SELECT total_paise FROM pricing_quote WHERE pool_id=?", Long.class, pool));
        assertEquals(List.of(17000L, 17000L), db.queryForList("SELECT due_paise FROM quote_share WHERE pool_id=?", Long.class, pool));
    }
}
