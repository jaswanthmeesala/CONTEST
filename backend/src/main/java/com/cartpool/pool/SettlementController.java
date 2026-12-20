package com.cartpool.pool;

import com.cartpool.pricing.PricingService;
import com.cartpool.pricing.QuoteRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.security.Principal;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/pools/{pool}/settlement")
class SettlementController {
    private final JdbcTemplate db;
    private final PricingService pricing;

    SettlementController(JdbcTemplate db, PricingService pricing) {
        this.db = db;
        this.pricing = pricing;
    }

    record Bill(@NotNull @Min(0) @Max(5_100_000_000L) Long totalPaise,
                @NotNull @Min(0) @Max(5_000_000_000L) Long discountPaise) {}
    record Entry(UUID id, String name, boolean mine, long duePaise, String status) {}
    record Ledger(boolean organizer, String payer, Bill bill, Long feePaise, List<Entry> entries) {}
    record Change(@NotNull UUID id, @NotNull Action action) {}
    enum Action { REPORT, CONFIRM, REOPEN }
    private record Member(UUID id, long items) {}

    @GetMapping
    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Ledger ledger(Principal principal, @PathVariable UUID pool) {
        var actor = UUID.fromString(principal.getName());
        var owner = db.query("""
                SELECT organizer_id FROM order_pool p WHERE p.id=? AND status='LOCKED'
                  AND (organizer_id=? OR EXISTS (SELECT 1 FROM quote_share WHERE pool_id=p.id AND user_id=?))
                """, (rs,i)->rs.getObject(1,UUID.class),pool,actor,actor).stream().findFirst().orElseThrow();
        boolean organizer = owner.equals(actor);
        String payer = db.queryForObject("SELECT display_name FROM app_user WHERE id=?",String.class,owner);
        return db.query("""
                SELECT total_paise,discount_paise,fee_paise FROM paid_bill WHERE pool_id=?
                """, (rs,i)-> new Ledger(organizer,payer,new Bill(rs.getLong(1),rs.getLong(2)),rs.getLong(3),
                    entries(pool,actor,owner)),pool).stream().findFirst()
                .orElse(new Ledger(organizer,payer,null,null,List.of()));
    }

    private List<Entry> entries(UUID pool, UUID actor, UUID owner) {
        return db.query("""
                SELECT r.user_id,u.display_name,r.due_paise,
                    CASE WHEN r.user_id=? THEN 'SELF' WHEN due_paise=0 THEN 'ZERO'
                         WHEN received_at IS NOT NULL THEN 'RECEIVED'
                         WHEN reported_at IS NOT NULL THEN 'REPORTED' ELSE 'PENDING' END
                FROM reimbursement r JOIN app_user u ON u.id=r.user_id
                WHERE pool_id=? AND (? OR user_id=?) ORDER BY u.display_name,r.user_id
                """,(rs,i)->new Entry(rs.getObject(1,UUID.class),rs.getString(2),
                actor.equals(rs.getObject(1,UUID.class)),rs.getLong(3),rs.getString(4)),
                owner,pool,actor.equals(owner),actor);
    }

    @PutMapping
    @Transactional
    public Ledger recordPayment(Principal principal, @PathVariable UUID pool, @Valid @RequestBody Bill bill) {
        var actor = UUID.fromString(principal.getName());
        db.query("""
                SELECT id FROM order_pool WHERE id=? AND organizer_id=? AND status='LOCKED' FOR UPDATE
                """,(rs,i)->rs.getObject(1,UUID.class),pool,actor).stream().findFirst().orElseThrow();
        var current = ledger(principal,pool);
        if (current.bill()!=null) {
            if (!current.bill().equals(bill)) throw new IllegalStateException("Bill already recorded");
            return current;
        }
        var members = db.query("""
                SELECT q.user_id,q.due_paise+q.discount_paise-q.fee_paise
                FROM quote_share q JOIN pool_participant p USING(pool_id,user_id)
                WHERE q.pool_id=? ORDER BY p.joined_at,q.user_id
                """,(rs,i)->new Member(rs.getObject(1,UUID.class),rs.getLong(2)),pool);
        long subtotal = members.stream().mapToLong(Member::items).sum();
        long fee = bill.totalPaise()+bill.discountPaise()-subtotal;
        if (fee<0 || fee>100_000_000 || bill.discountPaise()>subtotal) throw new IllegalArgumentException();
        var baskets = members.stream().map(m->new QuoteRequest.Member(m.items(),0L)).toList();
        var split = pricing.split(baskets,fee,bill.discountPaise());
        db.update("INSERT INTO paid_bill(pool_id,total_paise,discount_paise,fee_paise) VALUES(?,?,?,?)",
                pool,bill.totalPaise(),bill.discountPaise(),fee);
        for (int i=0;i<members.size();i++) {
            db.update("INSERT INTO reimbursement(pool_id,user_id,due_paise) VALUES(?,?,?)",
                    pool,members.get(i).id(),split.shares().get(i).duePaise());
        }
        return ledger(principal,pool);
    }

    @PatchMapping
    @Transactional
    public Ledger update(Principal principal,@PathVariable UUID pool,@Valid @RequestBody Change change) {
        var actor = UUID.fromString(principal.getName());
        boolean reporting = change.action()==Action.REPORT;
        if (reporting && !actor.equals(change.id())) throw new NoSuchElementException();
        String assignment = switch (change.action()) {
            case REPORT -> "reported_at=coalesce(reported_at,clock_timestamp())";
            case CONFIRM -> "received_at=coalesce(received_at,clock_timestamp())";
            case REOPEN -> "reported_at=NULL,received_at=NULL";
        };
        int changed = db.update("UPDATE reimbursement r SET "+assignment+"""
                 FROM order_pool p WHERE p.id=r.pool_id AND r.pool_id=? AND r.user_id=?
                 AND r.due_paise>0 AND r.user_id<>p.organizer_id
                 AND ((? AND r.received_at IS NULL) OR p.organizer_id=?)
                """,pool,change.id(),reporting,actor);
        if (changed==0) throw new NoSuchElementException();
        return ledger(principal,pool);
    }
}
