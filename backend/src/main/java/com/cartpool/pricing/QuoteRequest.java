package com.cartpool.pricing;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;

public record QuoteRequest(
        @NotNull @Size(min = 1, max = 50) List<@NotNull @Valid Member> members,
        @NotNull @Min(0) @Max(100_000_000) Long feePaise,
        @Valid Coupon coupon) {

    public record Member(
            @NotNull @Min(1) @Max(100_000_000) Long itemsPaise,
            @NotNull @Min(0) @Max(100_000_000) Long soloTotalPaise) {}

    public record Coupon(
            @NotNull @Min(1) @Max(100) Integer percent,
            @NotNull @Min(0) @Max(100_000_000) Long minimumPaise,
            @NotNull @Min(1) @Max(100_000_000) Long capPaise) {
        public long discount(long subtotal) {
            return subtotal < minimumPaise ? 0 : Math.min(capPaise, subtotal * percent / 100);
        }
    }
}
