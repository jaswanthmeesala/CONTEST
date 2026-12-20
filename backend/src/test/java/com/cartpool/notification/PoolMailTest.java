package com.cartpool.notification;

import com.cartpool.LocalDatabase;
import com.cartpool.pool.PoolService;
import jakarta.mail.*;
import jakarta.mail.internet.MimeMessage;
import java.io.*;
import java.net.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(LocalDatabase.class)
@ActiveProfiles("test")
class PoolMailTest {
    @Autowired JdbcTemplate db;
    @Autowired PoolService pools;
    @Autowired PoolNotifications inbox;
    @Autowired com.cartpool.ProviderLimits limits;

    private UUID person(String email,UUID group) {
        var id=db.queryForObject("INSERT INTO app_user(display_name) VALUES ('Test') RETURNING id",UUID.class);
        db.update("INSERT INTO account VALUES (?,?,?)",id,email,"unused");
        if(group!=null) db.update("INSERT INTO community_member(community_id,user_id) VALUES (?,?)",group,id);
        return id;
    }

    @Test void fansOutOnlyToMembersAndSendsOnePrivateMessageEach() throws Exception {
        var group=db.queryForObject("INSERT INTO community(name) VALUES ('Maple & Oak') RETURNING id",UUID.class);
        var a=person("a@example.test",group);
        var b=person("b@example.test",group);
        var outsider=person("c@example.test",null);
        var pool=pools.create(group,a,"Cafe <One>",Instant.now().plusSeconds(900),5000L,null);
        assertEquals(1,inbox.inbox(a::toString).size());
        assertEquals(1,inbox.inbox(b::toString).size());
        assertTrue(inbox.inbox(outsider::toString).isEmpty());
        assertEquals("PREVIEW",inbox.inbox(a::toString).getFirst().state());
        db.update("UPDATE pool_notification SET state='QUEUED' WHERE pool_id=?",pool);
        try(var smtp=new ServerSocket(0,4,InetAddress.getByName("127.0.0.1"));
            var worker=Executors.newSingleThreadExecutor()){
            smtp.setSoTimeout(10000);
            var captured=worker.submit(()->List.of(receive(smtp),receive(smtp)));
            var sender=new JavaMailSenderImpl();
            sender.setHost("127.0.0.1");
            sender.setPort(smtp.getLocalPort());
            sender.getJavaMailProperties().setProperty("mail.smtp.timeout","5000");
            var mailer=new PoolMailer(db,inbox,new MailConfig().smtp(sender,"cartpool@example.test"),limits);
            mailer.drain();
            mailer.drain();
            Set<String> recipients=new HashSet<>();
            for(var message:captured.get(15,TimeUnit.SECONDS)){
                assertEquals(1,message.getAllRecipients().length);
                recipients.add(message.getAllRecipients()[0].toString());
                assertTrue(message.getSubject().contains("Cafe <One>"));
                String body=content(message);
                assertTrue(body.contains("Join now"));
                assertTrue(body.contains("community="+group+"&amp;pool="+pool));
                assertTrue(body.contains("Cafe &lt;One&gt;"));
                assertTrue(body.contains("IST"));
            }
            assertEquals(Set.of("a@example.test","b@example.test"),recipients);
            assertEquals(2,db.queryForObject("SELECT count(*) FROM pool_notification WHERE pool_id=? AND state='SENT' AND attempts=1",Integer.class,pool));
        }
    }

    @Test void hostedDeliveryRequiresVerifiedOptInAndHonorsOptOut() throws Exception {
        var group=db.queryForObject("INSERT INTO community(name) VALUES ('Test') RETURNING id",UUID.class);
        var a=person("one@example.test",group);
        var b=person("two@example.test",group);
        var hosted=new PoolNotifications(db,"https://demo.example.test",true,"brevo");
        var optIn=new PoolNotifications.Preference(true);
        assertThrows(IllegalStateException.class,()->hosted.change(a::toString,optIn));
        db.update("UPDATE account SET google_subject=user_id::text WHERE user_id=?",a);
        hosted.change(a::toString,optIn);
        var pool=pools.create(group,a,"Cafe",Instant.now().plusSeconds(900),0L,null);
        db.update("DELETE FROM pool_notification WHERE pool_id=?",pool);
        hosted.enqueue(pool,group);
        assertEquals("PREVIEW",hosted.inbox(b::toString).getFirst().state());
        assertEquals("QUEUED",hosted.inbox(a::toString).getFirst().state());
        var server=com.sun.net.httpserver.HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var sent=new CopyOnWriteArrayList<String>();
        server.createContext("/",exchange->{
            sent.add(new String(exchange.getRequestBody().readAllBytes(),java.nio.charset.StandardCharsets.UTF_8));
            exchange.sendResponseHeaders("fake".equals(exchange.getRequestHeaders().getFirst("api-key"))?201:401,-1);
            exchange.close();
        });
        server.start();
        try {
            var delivery=new BrevoDelivery(new tools.jackson.databind.ObjectMapper(),"demo@example.test","fake",
                    URI.create("http://127.0.0.1:"+server.getAddress().getPort()));
            var worker=new PoolMailer(db,hosted,delivery,limits);
            worker.drain();
            worker.drain();
            assertEquals(1,sent.size());
            assertTrue(sent.getFirst().contains("one@example.test"));
            assertFalse(sent.getFirst().contains("two@example.test"));
            assertTrue(sent.getFirst().contains("https://demo.example.test/?community="));
            assertEquals("SENT",hosted.inbox(a::toString).getFirst().state());
            db.update("UPDATE pool_notification SET state='QUEUED',retry_at=now() WHERE pool_id=? AND user_id=?",pool,a);
            hosted.change(a::toString,new PoolNotifications.Preference(false));
            worker.drain();
            assertEquals(1,sent.size());
            assertTrue(limits.reserve("test",a,1,2));
            assertFalse(limits.reserve("test",a,1,2));
            assertTrue(limits.reserve("test",b,1,2));
            assertFalse(limits.reserve("test",UUID.randomUUID(),1,2));
        } finally {server.stop(0);}
    }

    private String content(Part part) throws Exception {
        var value=part.getContent();
        if(value instanceof Multipart multi){
            StringBuilder text=new StringBuilder();
            for(int i=0;i<multi.getCount();i++) text.append(content(multi.getBodyPart(i)));
            return text.toString();
        }
        return value.toString();
    }

    // Loopback SMTP sink. All test recipients use the reserved .test domain.
    private MimeMessage receive(ServerSocket server) throws Exception {
        try(var socket=server.accept()){
            socket.setSoTimeout(5000);
            var reader=new BufferedReader(new InputStreamReader(socket.getInputStream(),java.nio.charset.StandardCharsets.ISO_8859_1));
            var out=new PrintWriter(socket.getOutputStream(),true);
            out.print("220 localhost ready\r\n");
            out.flush();
            StringBuilder body=new StringBuilder();
            for(String cmd;(cmd=reader.readLine())!=null;){
                if(cmd.equals("QUIT")){out.print("221 bye\r\n");out.flush();break;}
                if(cmd.equals("DATA")){
                    out.print("354 send\r\n");out.flush();
                    String line;
                    while((line=reader.readLine())!=null && !line.equals(".")) body.append(line).append("\r\n");
                }
                out.print("250 OK\r\n");out.flush();
            }
            return new MimeMessage(Session.getInstance(new Properties()),
                new ByteArrayInputStream(body.toString().getBytes(java.nio.charset.StandardCharsets.ISO_8859_1)));
        }
    }
}
