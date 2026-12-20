package com.cartpool.swiggy;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;

class SwiggyCouponsTest {
    @Test void handlesNestedAndAlternateCouponFields() {
        var json=new ObjectMapper();
        var result=SwiggyController.cards(SwiggyController.sections(json.readTree("""
          {"data":{"couponSections":[{"coupons":[
            {"id":"SAVE","ribbonText":"₹100 off above ₹349","applicable":false},
            {"id":"OTHER","termsAndConditions":{"bulletTexts":["Check checkout"]}}
          ]}]}}
          """)));
        assertEquals(2,result.size());
        assertEquals(34900L,result.getFirst().rule().minimumPaise());
        assertEquals(false,result.getFirst().applicable());
        assertNull(result.getLast().rule());
    }

    @Test void distinguishesEmptyFromUnexpectedResponses() {
        var json=new ObjectMapper();
        assertTrue(SwiggyController.sections(json.readTree("{\"coupon_sections\":[]}")).isEmpty());
        for (String payload:java.util.List.of("{}", "{\"coupon_sections\":{}}",
                "{\"coupon_sections\":[],\"summary\":{\"total_coupons\":2}}")) {
            assertThrows(org.springframework.web.server.ResponseStatusException.class,
                    () -> SwiggyController.sections(json.readTree(payload)));
        }
    }

    @Test void distinguishesThresholdsFromRestrictions() {
        var cards=SwiggyController.cards(new ObjectMapper().readTree("""
          [{"coupons":[
            {"title":"SAVE60","subtitle":"60% off up to ₹110","description":"on orders above ₹179","applicable":false},
            {"title":"Flat ₹100 off above ₹349"},
            {"title":"Up to ₹250"},
            {"title":"Flat ₹200 off above ₹700","description":"Only with credit card"}
          ]}]
          """));
        assertEquals(4,cards.size());
        assertEquals(17900L,cards.get(0).rule().minimumPaise());
        assertEquals(11000L,cards.get(0).rule().capPaise());
        assertEquals(10000L,cards.get(1).rule().capPaise());
        assertNull(cards.get(2).rule());
        assertNull(cards.get(3).rule());
    }
}
