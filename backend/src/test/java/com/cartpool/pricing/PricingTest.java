package com.cartpool.pricing;

import com.cartpool.pricing.QuoteRequest.Coupon;
import com.cartpool.pricing.QuoteRequest.Member;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PricingTest {
    private final PricingService pricing = new PricingService();

    @Test
    void capsDiscountAtThresholdAndReconcilesShares() {
        var members = List.of(new Member(28000L, 33000L), new Member(32000L, 37000L),
                new Member(25000L, 30000L), new Member(20000L, 25000L));
        var quote = pricing.calculate(new QuoteRequest(members, 6000L, new Coupon(30, 105000L, 25000L)));
        assertEquals(25000, quote.discountPaise());
        assertEquals(86000, quote.totalPaise());
        assertEquals(39000, quote.savingsPaise());
        assertEquals(List.of(22833L, 25881L, 20548L, 16738L),
                quote.shares().stream().map(Quote.Share::duePaise).toList());
    }

    @Test
    void showsLossBelowMinimum() {
        var quote = pricing.calculate(new QuoteRequest(List.of(new Member(999L, 899L)), 50L,
                new Coupon(10, 1000L, 500L)));
        assertEquals(0, quote.discountPaise());
        assertEquals(-150, quote.savingsPaise());
    }

    @Test
    void distributesOddPaiseExactlyOnce() {
        var member = new Member(100L, 100L);
        var quote = pricing.calculate(new QuoteRequest(List.of(member, member, member), 2L,
                new Coupon(50, 0L, 1L)));
        assertEquals(301, quote.shares().stream().mapToLong(Quote.Share::duePaise).sum());
        assertEquals(new Quote.Share(1, 1, 100, 0L), quote.shares().getFirst());
    }

    @Test
    void givesExtraPaisaToLargestFraction() {
        var quote = pricing.calculate(new QuoteRequest(List.of(new Member(10L, 10L),
                new Member(20L, 20L)), 0L, new Coupon(5, 0L, 100L)));
        assertEquals(1, quote.discountPaise());
        assertEquals(1, quote.shares().getLast().discountPaise());
    }
}
