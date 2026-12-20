package com.cartpool.pool;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class OfferReaderTest {
    private final OfferReader reader=new OfferReader(new ObjectMapper(),null,true,"");

    @Test void hostedModelOnlyReceivesUnresolvedLinesWithConsent() throws Exception {
        var json=new ObjectMapper();
        var limits=org.mockito.Mockito.mock(com.cartpool.ProviderLimits.class);
        var user=java.util.UUID.randomUUID();
        org.mockito.Mockito.when(limits.reserve("groq",user,10,80)).thenReturn(true,true,false);
        var server=com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1",0),0);
        var requests=new java.util.concurrent.CopyOnWriteArrayList<String>();
        server.createContext("/",exchange->{
            var body=json.readTree(exchange.getRequestBody());
            requests.add(body.path("messages").path(1).path("content").asString());
            var content=json.writeValueAsString(java.util.Map.of("offers",java.util.List.of(
                    java.util.Map.of("percent",0,"minimum",600,"amount",85))));
            var bytes=json.writeValueAsBytes(java.util.Map.of("choices",java.util.List.of(
                    java.util.Map.of("message",java.util.Map.of("content",content)))));
            exchange.sendResponseHeaders(requests.size()==1?200:429,bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        try {
            var hosted=new OfferReader(json,limits,false,"fake",java.net.URI.create("http://127.0.0.1:"+server.getAddress().getPort()));
            String other="Knock ₹85 off when my basket hits ₹600";
            String text="Shop for 500 and get 100 off\n"+other;
            assertEquals(1,hosted.extract(new OfferReader.Text(text,false),user::toString).offers().size());
            assertTrue(requests.isEmpty());
            var result=hosted.extract(new OfferReader.Text(text,true),user::toString);
            assertEquals(java.util.List.of(other),requests);
            assertEquals(1,result.aiSuggestions());
            assertEquals(8500L,result.offers().getLast().capPaise());
            for (int i=0;i<2;i++) {
                var partial=hosted.extract(new OfferReader.Text(text,true),user::toString);
                assertTrue(partial.modelUnavailable());
                assertEquals(1,partial.offers().size());
                assertEquals(java.util.List.of(2),partial.unresolved());
            }
            assertEquals(2,requests.size());
        } finally {server.stop(0);}
    }

    @Test void commonPhrasingsDoNotDependOnOllama() {
        String[] lines={"shop for 500 and get 100 off","shop for 700, get 200 off",
                "150 off on orders above 649","60% off above 179 max discount 110",
                "flat 100 off on orders above 349","200 off on orders above 799",
                "Spend Rs. 1,200 and get ₹99.50 off"};
        for(String line:lines) assertNotNull(OfferPatterns.parse(line,1),line);
        for(int i=0;i<3;i++){
            var result=reader.extract(new OfferReader.Text(String.join("\n",lines),false),null);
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
