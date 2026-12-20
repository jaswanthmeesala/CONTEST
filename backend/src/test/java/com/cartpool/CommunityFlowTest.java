package com.cartpool;

import java.net.*;
import java.net.http.*;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties="cartpool.google.client-id=web-test",webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(LocalDatabase.class)
@ActiveProfiles("test")
class CommunityFlowTest {
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    org.springframework.security.oauth2.jwt.JwtDecoder decoder;

    @LocalServerPort int port;
    @Autowired JdbcTemplate db;
    private final ObjectMapper json = new ObjectMapper();
    private static final String CART = """
            {"soloTotalPaise":15000,"items":[{"name":"Private dosa","quantity":2,"unitPaise":6000}]}
            """;

    class Browser {
        final HttpClient http = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
        String token;
        String email = UUID.randomUUID() + "@example.com";

        JsonNode send(String method, String path, String body, int expected) throws Exception {
            var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/" + path))
                    .header("Content-Type", path.equals("auth/login") ?
                            "application/x-www-form-urlencoded" : "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(body));
            if (token != null) request.header("X-CSRF-TOKEN", token);
            var response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(expected, response.statusCode(), method + " " + path + " " + response.body());
            return response.body().isEmpty() ? null : json.readTree(response.body());
        }

        void csrf() throws Exception {
            token = send("GET", "auth/csrf", "", 200).get("token").asString();
        }

        void registerAndLogin() throws Exception {
            csrf();
            send("POST", "auth/register", """
                    {"displayName":"Tester","email":"%s","password":"test-example-1234"}
                    """.formatted(email), 201);
            login("test-example-1234", 204);
            csrf();
            assertEquals(email, send("GET", "auth/me", "", 200).get("email").asString());
        }

        void login(String password, int status) throws Exception {
            send("POST", "auth/login", "email=" + email + "&password=" + password, status);
        }

        String group() throws Exception {
            return "communities/" + send("POST", "communities", "{\"name\":\"Hostel\"}", 201).get("id").asString();
        }
    }

    @Test
    void requiresCsrfAndSessionAndRejectsDuplicateEmail() throws Exception {
        var a = new Browser();
        a.send("GET","communities","",401);
        assertEquals("ok",a.send("GET","health","",200).get("status").asString());
        a.send("GET","swiggy/status","",401);
        a.send("POST","auth/register","{}",403);
        a.registerAndLogin();
        a.send("POST","auth/register", """
                {"displayName":"Duplicate","email":"%s","password":"test-example-1234"}
                """.formatted(a.email.toUpperCase(java.util.Locale.ROOT)),409);
        a.send("POST","auth/logout","",204);
        a.send("GET","auth/me","",401);
        a.csrf();
        a.login("wrong",401);
    }

    @Test
    void googleCreatesSessionAndRequiresExplicitLinkForExistingEmails() throws Exception {
        var web = new Browser();
        web.csrf();
        String body = "{\"credential\":\"stub\"}";
        var nonce = web.send("GET","auth/google","",200).get("nonce").asString();
        var claims = org.springframework.security.oauth2.jwt.Jwt.withTokenValue("stub")
                .header("alg","RS256").issuer("https://accounts.google.com").subject(UUID.randomUUID().toString())
                .expiresAt(Instant.now().plusSeconds(300)).claim("nonce",nonce)
                .claim("email",web.email).claim("email_verified",true);
        org.mockito.Mockito.when(decoder.decode("stub")).thenReturn(
                claims.audience(java.util.List.of("wrong")).build(),
                claims.audience(java.util.List.of("web-test")).build());
        web.send("POST","auth/google",body,422);
        web.send("POST","auth/google",body,204);
        assertEquals(web.email,web.send("GET","auth/me","",200).get("email").asString());
        web.csrf();
        web.send("POST","auth/logout","",204);
        web.csrf();
        web.send("GET","auth/google","",200);
        web.send("POST","auth/google",body,422);

        var existing = new Browser();
        existing.registerAndLogin();
        var profile = existing.send("GET","auth/me","",200);
        var visitor = new Browser();
        visitor.csrf();
        claims.subject(UUID.randomUUID().toString()).claim("email",existing.email);
        for (var client : java.util.List.of(visitor,existing,visitor)) {
            String next = client.send("GET","auth/google","",200).get("nonce").asString();
            org.mockito.Mockito.when(decoder.decode("stub")).thenReturn(claims.claim("nonce",next).build());
            boolean linked = db.queryForObject("SELECT google_subject IS NOT NULL FROM account WHERE email=?",Boolean.class,existing.email);
            client.send("POST",client==existing?"auth/google/link":"auth/google",body,
                    client==existing || linked ? 204 : 409);
        }
        assertEquals(profile,visitor.send("GET","auth/me","",200));
    }

    @Test
    void expiredInviteCannotBeRedeemed() throws Exception {
        var owner = new Browser();
        owner.registerAndLogin();
        String group = owner.group();
        var invite = owner.send("POST", group + "/invites", "", 201);
        db.update("UPDATE community_invite SET expires_at=now() WHERE community_id=?",
                UUID.fromString(group.substring(group.indexOf('/')+1)));
        var guest = new Browser();
        guest.registerAndLogin();
        guest.send("POST","communities/join",invite.toString(),404);
    }

    @Test
    void privatePoolFromSignupThroughFinalShares() throws Exception {
        var owner = new Browser();
        var guest = new Browser();
        var other = new Browser();
        owner.registerAndLogin();
        guest.registerAndLogin();
        other.registerAndLogin();
        String group = owner.group();
        String invite = owner.send("POST",group+"/invites","",201).toString();
        owner.send("POST","communities/join",invite,409);
        guest.send("POST","communities/join",invite,200);
        other.send("POST","communities/join",invite,404);
        guest.send("POST",group+"/invites","",404);
        other.send("GET",group+"/members","",404);
        var members = guest.send("GET",group+"/members","",200);
        assertEquals(2,members.size());
        assertTrue(members.get(0).get("owner").asBoolean());
        assertTrue(members.get(1).get("me").asBoolean());
        assertFalse(members.toString().contains("@"));
        String pools = group + "/pools";
        other.send("GET",pools,"",404);
        String pool = owner.send("POST",pools,"""
                {"restaurant":"Cafe","deadline":"%s","feePaise":1000}
                """.formatted(Instant.now().plusSeconds(600)),201).get("id").asString();
        String cart = "pools/" + pool + "/cart";
        other.send("PUT",cart,CART,404);
        String simple = CART.substring(CART.indexOf(",")+1);
        owner.send("PUT",cart,"{"+simple,204);
        assertTrue(owner.send("GET",cart,"",200).get("soloTotalPaise").isNull());
        assertTrue(owner.send("POST","pools/"+pool+"/preview","{\"itemsPaise\":12000}",200)
                .get("savingsPaise").isNull());
        guest.send("GET",cart,"",404);
        guest.send("PUT",cart,CART.replace("Private dosa","Tea"),204);
        assertFalse(guest.send("GET",cart,"",200).toString().contains("Private dosa"));
        var summary = guest.send("GET",pools,"",200).get(0);
        assertEquals(2,summary.get("participants").asInt());
        assertEquals(24000,summary.get("subtotalPaise").asInt());
        assertFalse(summary.toString().contains("Private dosa"));
        guest.send("DELETE",cart,"",204);
        db.update("UPDATE order_pool SET deadline=now() WHERE id=?",UUID.fromString(pool));
        guest.send("PUT",cart,CART,409);
        service.closeIfDue(UUID.fromString(pool));
        assertTrue(owner.send("GET",pools,"",200).get(0).get("mySavingsPaise").isNull());
        assertEquals(13000,owner.send("GET",pools,"",200).get(0).get("myDuePaise").asInt());
        assertTrue(guest.send("GET",pools,"",200).get(0).get("myDuePaise").isNull());
    }

    @Autowired com.cartpool.pool.PoolService service;

    @Test
    void distributesBestCouponWithoutExposingOtherCarts() throws Exception {
        var a = new Browser();
        var b = new Browser();
        var outsider = new Browser();
        a.registerAndLogin();
        b.registerAndLogin();
        outsider.registerAndLogin();
        String group = a.group();
        b.send("POST","communities/join",a.send("POST",group+"/invites","",201).toString(),200);
        String pool = a.send("POST",group+"/pools","""
                {"restaurant":"Le Arebia","deadline":"%s","feePaise":20000,"offers":[
                 {"code":"Flat","minimumPaise":34900,"capPaise":10000},
                 {"code":"Twenty","percent":20,"minimumPaise":50000,"capPaise":20000}]}
                """.formatted(Instant.now().plusSeconds(600)),201).get("id").asString();
        String endpoint = "pools/"+pool;
        String preview = "{\"itemsPaise\":30000,\"soloTotalPaise\":35000}";
        outsider.send("POST",endpoint+"/preview",preview,404);
        assertEquals(-15000,a.send("POST",endpoint+"/preview",preview,200).get("savingsPaise").asInt());
        a.send("PUT",endpoint+"/cart","""
                {"soloTotalPaise":35000,"items":[{"name":"Private","unitPaise":15000,"quantity":2}]}
                """,204);
        b.send("PUT",endpoint+"/cart","""
                {"soloTotalPaise":30000,"items":[{"name":"Other","unitPaise":25000,"quantity":1}]}
                """,204);
        assertEquals(1000,a.send("POST",endpoint+"/preview",preview,200).get("savingsPaise").asInt());
        db.update("UPDATE order_pool SET deadline=now() WHERE id=?",UUID.fromString(pool));
        service.closeIfDue(UUID.fromString(pool));
        var summary = a.send("GET",group+"/pools","",200).get(0);
        assertEquals(1,summary.get("comparison").get("selected").asInt());
        assertEquals(1000,summary.get("mySavingsPaise").asInt());
        var split = b.send("GET",endpoint+"/split","",200);
        assertEquals(6000,split.get(0).get("discountPaise").asInt());
        assertEquals(5000,split.get(1).get("discountPaise").asInt());
        assertEquals(34000,split.get(0).get("duePaise").asInt());
        assertEquals(30000,split.get(1).get("duePaise").asInt());
        assertTrue(split.get(1).get("mine").asBoolean());
        assertFalse(split.toString().contains("Private"));
        outsider.send("GET",endpoint+"/split","",404);
        String ledger = endpoint + "/settlement";
        String bill = "{\"totalPaise\":65000,\"discountPaise\":11000}";
        outsider.send("GET",ledger,"",404);
        b.send("PUT",ledger,bill,404);
        a.send("PUT",ledger,"{\"totalPaise\":10,\"discountPaise\":0}",400);
        a.send("PUT",ledger,bill,200);
        assertEquals(21000,a.send("PUT",ledger,bill,200).get("feePaise").asInt());
        a.send("PUT",ledger,"{\"totalPaise\":65000,\"discountPaise\":0}",409);
        var entries=b.send("GET",ledger,"",200).get("entries");
        assertEquals(1,entries.size());
        assertEquals(30500,entries.get(0).get("duePaise").asInt());
        String change="{\"id\":\""+entries.get(0).get("id").asString()+"\",\"action\":\"CONFIRM\"}";
        b.send("PATCH",ledger,change,404);
        outsider.send("PATCH",ledger,change,404);
        b.send("PATCH",ledger,change.replace("CONFIRM","REPORT"),200);
        a.send("PATCH",ledger,change,200);
        assertEquals("RECEIVED",b.send("GET",ledger,"",200).get("entries").get(0).get("status").asString());
        a.send("PATCH",ledger,change.replace("CONFIRM","REOPEN"),200);
        assertEquals("PENDING",b.send("GET",ledger,"",200).get("entries").get(0).get("status").asString());
    }
}
