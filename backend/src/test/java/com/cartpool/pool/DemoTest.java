package com.cartpool.pool;

import com.cartpool.pricing.PricingService;
import com.cartpool.pricing.Quote;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DemoTest {
    @Test
    void previewsBalanceAndCompareAgainstDiscountedSoloOrders() {
        var restaurants = new DemoController(new PricingService()).preview();
        for (var restaurant : restaurants) {
            assertEquals(14, restaurant.examples().size());
            for (var example : restaurant.examples()) {
                var quote = example.quote();
                assertEquals(quote.totalPaise(), quote.shares().stream().mapToLong(Quote.Share::duePaise).sum());
                assertEquals(quote.discountPaise(), quote.shares().stream().mapToLong(Quote.Share::discountPaise).sum());
            }
        }
        var example = restaurants.getFirst().examples().stream()
                .filter(e -> e.items() == 40000 && e.quote().shares().size() == 2).findFirst().orElseThrow();
        assertEquals(14500, example.quote().discountPaise());
        assertEquals(33000, example.quote().shares().getFirst().duePaise());
        assertEquals(16500, example.quote().shares().getLast().duePaise());
        assertEquals(10500, example.quote().savingsPaise());
    }
}