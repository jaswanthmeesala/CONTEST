package com.cartpool.swiggy;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.io.IOException;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.*;
import tools.jackson.core.JacksonException;

@RestController
@RequestMapping("/api/swiggy")
class SwiggyController {
    private static final String HOST="https://mcp.swiggy.com";
    private static final String TOKEN="swiggy.access";
    private static final SecureRandom RANDOM=new SecureRandom();
    private final HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build();
    private final ObjectMapper json;
    private final String callback;
    private String clientId;
    @Value("${cartpool.swiggy.enabled:true}") private boolean enabled;
    @Value("${cartpool.swiggy.client-id:}") private String approvedClient;


    SwiggyController(ObjectMapper json,@Value("${cartpool.swiggy.callback:http://localhost:5176/api/swiggy/callback}") String callback) {
        this.json=json;
        this.callback=callback;
    }

    private static String encode(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String nonce() {
        byte[] bytes=new byte[32];
        RANDOM.nextBytes(bytes);
        return encode(bytes);
    }

    private static String form(Map<String,String> values) {
        return values.entrySet().stream().map(e->e.getKey()+"="+URLEncoder.encode(e.getValue(),StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
    }

    private JsonNode post(String path,Object payload,String token) {
        boolean encoded=payload instanceof String;
        var builder=HttpRequest.newBuilder(URI.create(HOST+path)).timeout(Duration.ofSeconds(20))
                .header("Content-Type",encoded?"application/x-www-form-urlencoded":"application/json")
                .header("Accept","application/json, text/event-stream");
        if(token!=null) builder.header("Authorization","Bearer "+token);
        try {
            var response=client.send(builder.POST(HttpRequest.BodyPublishers.ofString(
                    encoded?(String)payload:json.writeValueAsString(payload))).build(),HttpResponse.BodyHandlers.ofString());
            if(response.statusCode()==401) throw new ResponseStatusException(HttpStatus.FAILED_DEPENDENCY);
            if(response.statusCode()/100!=2) throw new IOException();
            String body=response.body();
            if(response.headers().firstValue("content-type").orElse("").contains("text/event-stream"))
                body=body.lines().filter(line->line.startsWith("data:")).map(line->line.substring(5).strip())
                        .filter(line->line.contains("\"result\"")).findFirst().orElseThrow(IOException::new);
            return json.readTree(body);
        } catch(InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
        } catch(IOException | JacksonException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
        }
    }

    private synchronized String registration() {
        if(!enabled) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        if(!approvedClient.isBlank()) return approvedClient;
        if(clientId==null) {
            var reply=post("/auth/register",Map.of("client_name","CartPool local menu lookup",
                    "redirect_uris",List.of(callback),"grant_types",List.of("authorization_code"),
                    "response_types",List.of("code"),"token_endpoint_auth_method","none"),null);
            clientId=reply.path("client_id").asString(null);
            if(clientId==null) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
        }
        return clientId;
    }

    record Pending(String state,String verifier,long expires) {}

    @PostMapping("/connect")
    Map<String,String> connect(HttpSession session) throws GeneralSecurityException {
        String id=registration();
        var pending=new Pending(nonce(),nonce(),System.currentTimeMillis()+600000);
        session.setAttribute("swiggy.pending",pending);
        String challenge=encode(MessageDigest.getInstance("SHA-256").digest(pending.verifier().getBytes(StandardCharsets.US_ASCII)));
        return Map.of("url",HOST+"/auth/authorize?"+form(Map.of("client_id",id,"redirect_uri",callback,
                "response_type","code","state",pending.state(),"code_challenge",challenge,
                "code_challenge_method","S256","scope","mcp:tools")));
    }

    @GetMapping("/callback")
    org.springframework.http.ResponseEntity<Void> callback(HttpSession session,
            @RequestParam(required=false) String code,@RequestParam(required=false) String state) {
        var pending=(Pending)session.getAttribute("swiggy.pending");
        if(pending==null || !pending.state().equals(state) || pending.expires()<System.currentTimeMillis())
            throw new IllegalArgumentException();
        session.removeAttribute("swiggy.pending");
        if(code!=null) {
            var result=post("/auth/token",form(Map.of("client_id",registration(),"code",code,
                    "code_verifier",pending.verifier(),"grant_type","authorization_code","redirect_uri",callback)),null);
            String token=result.path("access_token").asString(null);
            if(token==null) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
            session.setAttribute(TOKEN,token);
        }
        return org.springframework.http.ResponseEntity.status(303).location(URI.create("/")).build();
    }

    @GetMapping("/status")
    Map<String,Boolean> status(HttpSession session) { return Map.of("enabled",enabled,"connected",enabled && session.getAttribute(TOKEN)!=null); }

    @DeleteMapping("/connection")
    void disconnect(HttpSession session) { session.removeAttribute(TOKEN); session.removeAttribute("swiggy.pending"); }

    private JsonNode tool(HttpSession session,String name,Map<String,Object> args) {
        if(!enabled) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        String token=(String)session.getAttribute(TOKEN);
        if(token==null) throw new ResponseStatusException(HttpStatus.FAILED_DEPENDENCY);
        var response=post("/food",Map.of("jsonrpc","2.0","method","tools/call","id",1,
                "params",Map.of("name",name,"arguments",args)),token);
        var result=response.path("result");
        var envelope=result.path("structuredContent");
        if (!envelope.isObject()) {
            for (var part:result.path("content")) {
                String text=part.path("text").asString("").strip();
                if (!text.startsWith("{")) continue;
                try { envelope=json.readTree(text); break; }
                catch (JacksonException ignored) { /* Ignore non-JSON commentary. */ }
            }
        }
        if(result.path("isError").asBoolean(false)||envelope.path("success").asBoolean(true)==false)
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
        var data=envelope.has("data")?envelope.get("data"):envelope;
        if(!data.isObject()) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
        return data;
    }

    record Address(String id,String label) {}
    @GetMapping("/addresses")
    List<Address> addresses(HttpSession session) {
        var addresses=new ArrayList<Address>();
        for(var a:tool(session,"get_addresses",Map.of()).path("addresses"))
            addresses.add(new Address(a.path("id").asString(),a.path("addressTag").asString("Saved")+" · "+a.path("addressLine").asString("")));
        return addresses;
    }

    record Search(@NotBlank @Size(max=150) String addressId,@NotBlank @Size(max=120) String query) {}
    @PostMapping("/restaurants")
    JsonNode restaurants(HttpSession session,@RequestBody @Valid Search search) {
        return tool(session,"search_restaurants",Map.of("addressId",search.addressId(),"query",search.query())).path("restaurants");
    }

    record Menu(@NotBlank @Size(max=150) String addressId,@NotBlank @Size(max=96) String restaurantId,@Min(1) @Max(100) int page) {}
    record Checkout(String restaurant,JsonNode pricing,JsonNode offers,JsonNode methods,JsonNode sections) {}

    record Card(String label, String terms, com.cartpool.pool.Offer rule, Boolean applicable) {}

    // A missing field must never be reported as a successful lookup with zero coupons.
    static JsonNode sections(JsonNode reply) {
        var data=reply;
        for(int depth=0;depth<3 && data.isObject();depth++) {
            for(String field:List.of("coupon_sections","couponSections")) {
                var sections=data.path(field);
                if(!sections.isArray()) continue;
                if (data.path("summary").path("total_coupons").asInt(0)>0 &&
                        java.util.stream.StreamSupport.stream(sections.spliterator(),false)
                            .noneMatch(s->!s.path("coupons").isEmpty()))
                    throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
                return sections;
            }
            data=data.path("data");
        }
        throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
    }

    static List<Card> cards(JsonNode sections) {
        var results = new LinkedHashSet<Card>();
        for (var section : sections) {
            if (!section.path("coupons").isArray()) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
            for (var c : section.path("coupons")) {
                var lines = new LinkedHashSet<String>();
                for (String key : List.of("title","subtitle","description","ribbon_text","ribbonText"))
                    lines.add(c.path(key).asString("").strip());
                var terms=c.has("terms_and_conditions")?c.path("terms_and_conditions"):c.path("termsAndConditions");
                lines.add(terms.path("title").asString("").strip());
                for (var term : terms.has("bullet_texts")?terms.path("bullet_texts"):terms.path("bulletTexts"))
                    lines.add(term.asString("").strip());
                lines.remove("");
                String text = String.join(" · ",lines);
                String label = c.path("id").asString("").strip();
                if (text.isBlank() && label.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
                if (text.isBlank()) text="Terms unavailable. Verify in Swiggy.";
                for (String line : lines) {
                    if (line.matches("(?:USE )?[A-Z0-9_-]{3,30}")) {
                        label = line.replaceFirst("^USE ","");
                        break;
                    }
                }
                if (label.isBlank() || label.length()>36) label = "Offer " + (results.size()+1);
                var rules = new HashSet<com.cartpool.pool.Offer>();
                String previous = "";
                for (String line : lines) {
                    String part = line.replaceAll("[.!]+$","").replaceAll("[|•]"," ").strip();
                    if (part.length() < 500) {
                        rules.add(com.cartpool.pool.OfferPatterns.coupon(label,part));
                        rules.add(com.cartpool.pool.OfferPatterns.coupon(label,previous+" "+part));
                        previous = part;
                    }
                }
                rules.remove(null);
                boolean restricted = text.matches("(?is).*\\b(card|credit|debit|bank|upi|wallet|cashback|online only|select items|selected items|new users|first order|not valid on cod)\\b.*");
                results.add(new Card(label,text,!restricted && rules.size()==1 ? rules.iterator().next() : null,
                        c.path("applicable").isBoolean()?c.path("applicable").asBoolean():null));
            }
        }
        return List.copyOf(results);
    }

    @PostMapping("/coupons")
    List<Card> coupons(HttpSession session,@Valid @RequestBody Menu request) {
        var response=tool(session,"fetch_food_coupons",Map.of("addressId",request.addressId(),
                "restaurantId",request.restaurantId()));
        return cards(sections(response));
    }

    @PostMapping("/checkout")
    Checkout checkout(HttpSession session,@Valid @RequestBody Menu request) {
        var cart=tool(session,"get_food_cart",Map.of("addressId",request.addressId()));
        var payload=cart.path("data");
        if(!request.restaurantId().equals(payload.path("restaurant").path("id").asString(""))
                || !request.addressId().equals(cart.path("addressId").asString(""))
                || !payload.path("pricing").path("to_pay").isNumber())
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY);
        var coupons=tool(session,"fetch_food_coupons",Map.of("addressId",request.addressId(),
                "restaurantId",request.restaurantId()));
        return new Checkout(payload.path("restaurant").path("name").asString("Swiggy"),
                payload.path("pricing"),payload.path("offers"),cart.path("availablePaymentMethods"),
                sections(coupons));
    }
    @PostMapping("/menu")
    JsonNode menu(HttpSession session,@RequestBody @Valid Menu menu) {
        return tool(session,"get_restaurant_menu",Map.of("addressId",menu.addressId(),"restaurantId",menu.restaurantId(),"page",menu.page()));
    }
}
