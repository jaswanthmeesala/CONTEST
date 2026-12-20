package com.cartpool.pool;

import com.cartpool.pricing.QuoteRequest;
import com.cartpool.pool.PoolService.Item;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.security.Principal;
import java.time.Instant;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class PoolController {
    private final PoolService pools;
    private final JdbcTemplate db;

    PoolController(PoolService pools, JdbcTemplate db) {
        this.pools = pools;
        this.db = db;
    }

    record Create(@NotBlank @Size(max=120) String restaurant, @NotNull Instant deadline,
                  @NotNull @Min(0) @Max(100_000_000) Long feePaise, @Valid QuoteRequest.Coupon coupon,
                  @Size(max=20) List<@NotNull @Valid Offer> offers, @Pattern(regexp="[a-zA-Z0-9_-]{1,96}") String swiggyId) {}
    record Created(UUID id) {}
    record Preview(@NotNull @Min(1) @Max(100_000_000) Long itemsPaise,
                   @Min(0) @Max(100_000_000) Long soloTotalPaise) {}

    @PostMapping("/pools/{id}/preview")
    com.cartpool.pricing.Quote.Share preview(Principal actor,@PathVariable UUID id,@Valid @RequestBody Preview draft) {
        return pools.preview(id, UUID.fromString(actor.getName()), draft.itemsPaise(),draft.soloTotalPaise());
    }
    record Cart(@Min(0) @Max(100_000_000) Long soloTotalPaise,
                @NotEmpty @Size(max=50) List<@NotNull @Valid Item> items) {}
    record Summary(UUID id, String restaurant, Instant deadline, String status, long feePaise,
                   int participants, long subtotalPaise, boolean joined, Long myDuePaise, Long mySavingsPaise,
                   Integer couponPercent, Long minimumPaise, Long capPaise, Long myFeePaise, Long myDiscountPaise,
                   Offer.Comparison comparison, String swiggyId, boolean organizer) {}

    @PostMapping("/communities/{community}/pools")
    @ResponseStatus(HttpStatus.CREATED)
    Created create(Principal actor, @PathVariable UUID community, @RequestBody @Valid Create input) {
        return new Created(pools.createWithOffers(community, UUID.fromString(actor.getName()), input.restaurant().strip(),
                input.deadline(), input.feePaise(), input.coupon(), input.offers(), input.swiggyId()));
    }

    @GetMapping("/communities/{community}/pools")
    List<Summary> list(Principal actor, @PathVariable UUID community) {
        UUID user = UUID.fromString(actor.getName());
        if (!db.queryForObject("SELECT EXISTS(SELECT 1 FROM community_member WHERE community_id=? AND user_id=?)",
                Boolean.class, community, user)) throw new NoSuchElementException();
        return db.query("""
                SELECT p.id,p.restaurant,p.deadline,p.status,p.fee_paise,p.coupon_percent,p.minimum_paise,p.cap_paise,p.offers,p.swiggy_id,p.organizer_id,
                  s.fee_paise AS my_fee,s.discount_paise AS my_discount,
                  count(DISTINCT i.user_id) AS participants, coalesce(sum(i.quantity*i.unit_paise),0) AS subtotal,
                  coalesce(bool_or(i.user_id=m.user_id),false) AS joined, s.due_paise,s.savings_paise
                FROM order_pool p JOIN community_member m ON m.community_id=p.community_id AND m.user_id=?
                LEFT JOIN cart_item i ON i.pool_id=p.id
                LEFT JOIN quote_share s ON s.pool_id=p.id AND s.user_id=m.user_id
                WHERE p.community_id=?
                GROUP BY p.id,s.due_paise,s.savings_paise,s.fee_paise,s.discount_paise ORDER BY p.deadline DESC,p.id
                """, (rs, i) -> new Summary(rs.getObject("id", UUID.class), rs.getString("restaurant"),
                rs.getTimestamp("deadline").toInstant(), rs.getString("status"), rs.getLong("fee_paise"),
                rs.getInt("participants"), rs.getLong("subtotal"), rs.getBoolean("joined"),
                rs.getObject("due_paise", Long.class), rs.getObject("savings_paise", Long.class),
                rs.getObject("coupon_percent", Integer.class), rs.getObject("minimum_paise", Long.class),
                rs.getObject("cap_paise", Long.class), rs.getObject("my_fee", Long.class),
                rs.getObject("my_discount", Long.class), pools.compare(rs.getString("offers"), rs.getLong("subtotal")),
                rs.getString("swiggy_id"),user.equals(rs.getObject("organizer_id",UUID.class))), user, community);
    }

    record Split(boolean mine, long itemsPaise, long discountPaise, long feePaise, long duePaise) {}

    @GetMapping("/pools/{pool}/split")
    List<Split> split(Principal actor, @PathVariable UUID pool) {
        var user = UUID.fromString(actor.getName());
        var rows = db.query("""
                SELECT s.user_id=?, s.due_paise+s.discount_paise-s.fee_paise,
                       s.discount_paise,s.fee_paise,s.due_paise
                FROM quote_share s JOIN pool_participant p USING(pool_id,user_id)
                WHERE s.pool_id=? AND EXISTS (
                    SELECT 1 FROM quote_share me WHERE me.pool_id=s.pool_id AND me.user_id=?)
                ORDER BY p.joined_at,p.user_id
                """, (rs,i) -> new Split(rs.getBoolean(1), rs.getLong(2), rs.getLong(3),
                rs.getLong(4), rs.getLong(5)), user, pool, user);
        if (rows.isEmpty()) throw new NoSuchElementException();
        return rows;
    }

    @PutMapping("/pools/{pool}/cart")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void replace(Principal actor, @PathVariable UUID pool, @RequestBody @Valid Cart cart) {
        pools.replaceCart(pool, UUID.fromString(actor.getName()), cart.soloTotalPaise(), cart.items());
    }

    @GetMapping("/pools/{pool}/cart")
    Cart cart(Principal actor, @PathVariable UUID pool) {
        var rows = db.query("""
                SELECT p.solo_total_paise, i.name, i.quantity, i.unit_paise
                FROM pool_participant p JOIN cart_item i USING(pool_id,user_id)
                WHERE p.pool_id=? AND p.user_id=? ORDER BY i.position
                """, (rs, i) -> new Line(rs.getObject(1, Long.class),
                new PoolService.Item(rs.getString(2), rs.getInt(3), rs.getLong(4))),
                pool, UUID.fromString(actor.getName()));
        if (rows.isEmpty()) throw new NoSuchElementException();
        return new Cart(rows.getFirst().solo(), rows.stream().map(Line::item).toList());
    }

    private record Line(Long solo, PoolService.Item item) {}

    @DeleteMapping("/pools/{pool}/cart")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void leave(Principal actor, @PathVariable UUID pool) {
        pools.leave(pool, UUID.fromString(actor.getName()));
    }
}
