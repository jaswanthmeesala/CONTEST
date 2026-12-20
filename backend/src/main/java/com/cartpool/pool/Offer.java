package com.cartpool.pool;

import com.cartpool.pricing.QuoteRequest.Coupon;
import jakarta.validation.constraints.*;
import java.util.List;

public record Offer(@NotBlank @Size(max=36) String code,
                    @Min(1) @Max(100) Integer percent,
                    @NotNull @Min(0) @Max(100_000_000) Long minimumPaise,
                    @NotNull @Min(1) @Max(100_000_000) Long capPaise) {
    // A flat offer is capped at both the flat amount and the basket value.
    Coupon rule() {
        return new Coupon(percent == null ? 100 : percent, minimumPaise, capPaise);
    }

    record Comparison(List<Offer> offers, Integer selected, long discountPaise) {
        Coupon winner() { return selected == null ? null : offers.get(selected).rule(); }
    }

    static Comparison compare(List<Offer> offers, long subtotal) {
        long best = 0;
        Integer selected = null;
        for (int i = 0; i < offers.size(); i++) {
            var offer = offers.get(i);
            long discount = offer.rule().discount(subtotal);
            if (discount > best) {
                selected = i;
                best = discount;
            }
        }
        return new Comparison(offers, selected, best);
    }
}
