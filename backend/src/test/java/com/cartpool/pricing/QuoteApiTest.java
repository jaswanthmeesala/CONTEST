package com.cartpool.pricing;

import com.cartpool.LocalDatabase;
import org.springframework.context.annotation.Import;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.HttpClientErrorException;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(LocalDatabase.class)
@org.springframework.test.context.ActiveProfiles("test")
class QuoteApiTest {
    @LocalServerPort int port;

    private Quote post(String json) {
        return RestClient.create().post().uri("http://localhost:" + port + "/api/quotes")
                .header("Content-Type", "application/json").body(json).retrieve().body(Quote.class);
    }

    @Test
    void acceptsCheckoutWithoutCoupon() {
        var quote = post("""
                {"members":[{"itemsPaise":10000,"soloTotalPaise":12000}],"feePaise":500}
                """);
        assertEquals(10500, quote.totalPaise());
        assertEquals(1500, quote.savingsPaise());
    }

    @Test
    void rejectsInvalidInputsBeforeCalculation() {
        for (String members : new String[]{"[]", "[null]", "[{}]",
                "[{\"itemsPaise\":0,\"soloTotalPaise\":100}]"}) {
            assertThrows(HttpClientErrorException.BadRequest.class,
                    () -> post("{\"members\":" + members + ",\"feePaise\":0}"));
        }
    }
}
