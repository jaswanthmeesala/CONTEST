package com.cartpool.pool;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class OfferReaderTest {
    private final OfferReader reader=new OfferReader(new ObjectMapper());

    @Test void commonPhrasingsDoNotDependOnOllama() {
        String[] lines={"shop for 500 and get 100 off","shop for 700, get 200 off",
                "150 off on orders above 649","60% off above 179 max discount 110",
                "flat 100 off on orders above 349","200 off on orders above 799",
                "Spend Rs. 1,200 and get ₹99.50 off"};
        for(String line:lines) assertNotNull(OfferPatterns.parse(line,1),line);
        for(int i=0;i<3;i++){
            var result=reader.extract(new OfferReader.Text(String.join("\n",lines)));
            assertFalse(result.modelUnavailable());
            assertTrue(result.unresolved().isEmpty());
            var offers=result.offers();
            assertEquals(7,offers.size());
            assertEquals(new Offer("Offer 1",null,50000L,10000L),offers.get(0));
            assertEquals(new Offer("Offer 2",null,70000L,20000L),offers.get(1));
            assertEquals(new Offer("Offer 4",60,17900L,11000L),offers.get(3));
            assertEquals(new Offer("Offer 7",null,120000L,9950L),offers.get(6));
        }
    }
}
