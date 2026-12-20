package com.cartpool.pool;

import com.cartpool.pricing.QuoteRequest.Coupon;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "order_pool")
class OrderPool {
    @Id UUID id;
    UUID communityId;
    UUID organizerId;
    @Column(columnDefinition = "text")
    String offers = "[]";
    String swiggyId;
    String restaurant;
    Instant deadline;
    long feePaise;
    Integer couponPercent;
    Long minimumPaise;
    Long capPaise;

    enum Status { OPEN, LOCKED, EXPIRED }

    @Enumerated(EnumType.STRING)
    Status status = Status.OPEN;

    protected OrderPool() {}

    OrderPool(UUID communityId, UUID organizerId, String restaurant, Instant deadline,
              long feePaise, Coupon coupon) {
        this.id = UUID.randomUUID();
        this.communityId = communityId;
        this.organizerId = organizerId;
        this.restaurant = restaurant;
        this.deadline = deadline;
        this.feePaise = feePaise;
        if (coupon != null) {
            couponPercent = coupon.percent();
            minimumPaise = coupon.minimumPaise();
            capPaise = coupon.capPaise();
        }
    }

    Coupon coupon() {
        return couponPercent == null ? null : new Coupon(couponPercent, minimumPaise, capPaise);
    }
}
