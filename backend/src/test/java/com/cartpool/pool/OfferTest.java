package com.cartpool.pool;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class OfferTest {
    final List<Offer> rules = List.of(
            new Offer("60%",60,17900L,11000L),new Offer("100",null,34900L,10000L),
            new Offer("200",null,79900L,20000L),new Offer("150",null,64900L,15000L));

    @Test void reevaluatesEligibleDiscounts() {
        assertNull(Offer.compare(rules,17899).selected());
        assertEquals(10740,Offer.compare(rules,17900).discountPaise());
        assertEquals(11000,Offer.compare(rules,55000).discountPaise());
        assertEquals(0,Offer.compare(rules,55000).selected());
        assertEquals(3,Offer.compare(rules,64900).selected());
        assertEquals(15000,Offer.compare(rules,79899).discountPaise());
        assertEquals(2,Offer.compare(rules,79900).selected());
        assertEquals(20000,Offer.compare(rules,79900).discountPaise());
    }

    @Test void noStackingOrNegativeBills() {
        var offers = List.of(new Offer("First",null,0L,10000L),new Offer("Second",100,0L,20000L));
        assertEquals(0,Offer.compare(offers,6000).selected());
        assertEquals(6000,Offer.compare(offers,6000).discountPaise());
    }
}
