package com.cartpool.pool;

import com.cartpool.pricing.PricingService;
import com.cartpool.notification.PoolNotifications;
import jakarta.persistence.EntityManager;
import tools.jackson.databind.ObjectMapper;
import java.util.Arrays;
import com.cartpool.pricing.QuoteRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@Transactional
public class PoolService {
    private final PoolRepository pools;
    private final JdbcTemplate db;
    private final PricingService pricing;

    private final ObjectMapper json;

    private final PoolNotifications notifications;
    private final EntityManager entities;

    public PoolService(PoolRepository pools, JdbcTemplate db, PricingService pricing, ObjectMapper json,
                       PoolNotifications notifications, EntityManager entities) {
        this.notifications=notifications;
        this.entities=entities;
        this.json = json;
        this.pools = pools;
        this.db = db;
        this.pricing = pricing;
    }

    public record Item(@NotBlank @Size(max = 120) String name,
                       @Min(1) @Max(100) int quantity,
                       @Min(1) @Max(100_000_000) long unitPaise) {}

    public UUID create(UUID community, UUID organizer, @NotBlank @Size(max = 120) String restaurant,
                       @NotNull Instant deadline, @Min(0) @Max(100_000_000) long fee,
                       @Valid QuoteRequest.Coupon coupon) {
        return createWithOffers(community, organizer, restaurant, deadline, fee, coupon, null, null);
    }

    public UUID createWithOffers(UUID community, UUID organizer, String restaurant, Instant deadline,
                                 long fee, QuoteRequest.Coupon coupon, List<Offer> offers, String swiggyId) {
        if (coupon != null && offers != null) throw new IllegalArgumentException();
        if (offers == null) offers = coupon == null ? List.of() : List.of(
                new Offer("Offer 1", coupon.percent(), coupon.minimumPaise(), coupon.capPaise()));
        requireMember(community, organizer);
        if (!deadline.isAfter(databaseTime())) {
            throw new IllegalArgumentException("Deadline must be in the future");
        }
        var pool = new OrderPool(community, organizer, restaurant, deadline, fee, coupon);
        pool.offers = json.writeValueAsString(offers);
        pool.swiggyId = swiggyId;
        pools.save(pool);
        entities.flush();
        notifications.enqueue(pool.id,community);
        return pool.id;
    }

    Offer.Comparison compare(String rules, long subtotal) {
        return Offer.compare(Arrays.asList(json.readValue(rules, Offer[].class)), subtotal);
    }

    // Replacing the whole cart makes repeated submissions safe and preserves join order.
    public void replaceCart(UUID poolId, UUID userId, @Min(0) @Max(100_000_000) Long soloTotal,
                            @NotEmpty @Size(max = 50) List<@NotNull @Valid Item> items) {
        var pool = editablePool(poolId, userId);
        if (items.stream().mapToLong(i -> i.quantity() * i.unitPaise()).sum() > 100_000_000) {
            throw new IllegalArgumentException("Cart exceeds pricing limit");
        }
        db.update("""
                INSERT INTO pool_participant(pool_id, community_id, user_id, solo_total_paise)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (pool_id, user_id) DO UPDATE SET solo_total_paise = excluded.solo_total_paise
                """, poolId, pool.communityId, userId, soloTotal);
        if (db.queryForObject("SELECT count(*) FROM pool_participant WHERE pool_id=?", Long.class, poolId) > 50) {
            throw new IllegalStateException("Pool is full");
        }
        db.update("DELETE FROM cart_item WHERE pool_id=? AND user_id=?", poolId, userId);
        for (int index = 0; index < items.size(); index++) {
            var item = items.get(index);
            db.update("""
                    INSERT INTO cart_item(pool_id,user_id,position,name,quantity,unit_paise)
                    VALUES (?,?,?,?,?,?)
                    """, poolId, userId, index, item.name(), item.quantity(), item.unitPaise());
        }
    }

    public void leave(UUID poolId, UUID userId) {
        editablePool(poolId, userId);
        db.update("DELETE FROM pool_participant WHERE pool_id=? AND user_id=?", poolId, userId);
    }

    private record Basket(UUID user, QuoteRequest.Member member) {}

    private List<Basket> baskets(UUID poolId) {
        return db.query("""
                SELECT p.user_id, p.solo_total_paise, sum(i.quantity * i.unit_paise) AS items
                FROM pool_participant p JOIN cart_item i USING (pool_id, user_id)
                WHERE p.pool_id=?
                GROUP BY p.pool_id, p.user_id, p.joined_at, p.solo_total_paise
                ORDER BY p.joined_at, p.user_id
                """, (rs, n) -> new Basket(rs.getObject("user_id", UUID.class),
                new QuoteRequest.Member(rs.getLong("items"), rs.getObject("solo_total_paise", Long.class))), poolId);
    }

    @Transactional(readOnly=true, isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public com.cartpool.pricing.Quote.Share preview(UUID id, UUID user, long items, Long solo) {
        var pool = pools.findById(id).orElseThrow();
        requireMember(pool.communityId,user);
        if (pool.status!=OrderPool.Status.OPEN || !databaseTime().isBefore(pool.deadline))
            throw new IllegalStateException();
        var all = baskets(id);
        int index=0;
        while(index<all.size() && !all.get(index).user().equals(user)) index++;
        var own = new Basket(user,new QuoteRequest.Member(items,solo));
        if(index<all.size()) all.set(index,own);
        else if(index<50) all.add(own);
        else throw new IllegalStateException();
        long subtotal=all.stream().mapToLong(b->b.member().itemsPaise()).sum();
        return pricing.split(all.stream().map(Basket::member).toList(),pool.feePaise,
                compare(pool.offers,subtotal).discountPaise()).shares().get(index);
    }

    public boolean closeIfDue(UUID poolId) {
        var pool = pools.lockById(poolId).orElseThrow();
        if (pool.status != OrderPool.Status.OPEN || databaseTime().isBefore(pool.deadline)) {
            return false;
        }
        var baskets = baskets(poolId);
        if (baskets.isEmpty()) {
            pool.status = OrderPool.Status.EXPIRED;
            return true;
        }
        long subtotal = baskets.stream().mapToLong(b -> b.member().itemsPaise()).sum();
        var quote = pricing.calculate(new QuoteRequest(baskets.stream().map(Basket::member).toList(),
                pool.feePaise, compare(pool.offers, subtotal).winner()));
        db.update("INSERT INTO pricing_quote(pool_id,total_paise,discount_paise) VALUES (?,?,?)",
                poolId, quote.totalPaise(), quote.discountPaise());
        for (int i = 0; i < baskets.size(); i++) {
            var s = quote.shares().get(i);
            db.update("""
                    INSERT INTO quote_share(pool_id,user_id,due_paise,discount_paise,fee_paise,savings_paise)
                    VALUES (?,?,?,?,?,?)
                    """, poolId, baskets.get(i).user(), s.duePaise(), s.discountPaise(), s.feePaise(), s.savingsPaise());
        }
        pool.status = OrderPool.Status.LOCKED;
        return true;
    }

    private OrderPool editablePool(UUID poolId, UUID userId) {
        var pool = pools.lockById(poolId).orElseThrow();
        requireMember(pool.communityId, userId);
        if (pool.status != OrderPool.Status.OPEN || !databaseTime().isBefore(pool.deadline)) {
            throw new IllegalStateException("Pool is closed");
        }
        return pool;
    }

    private void requireMember(UUID community, UUID user) {
        if (!db.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM community_member WHERE community_id=? AND user_id=?)
                """, Boolean.class, community, user)) {
            throw new SecurityException("Membership required");
        }
    }

    private Instant databaseTime() {
        // now() is fixed at transaction start, possibly before waiting for the row lock.
        return db.queryForObject("SELECT clock_timestamp()", OffsetDateTime.class).toInstant();
    }
}
