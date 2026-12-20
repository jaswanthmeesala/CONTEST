package com.cartpool.notification;

import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.mail.javamail.*;
import tools.jackson.databind.ObjectMapper;

interface MailDelivery {
    void send(String recipient, PoolNotice notice) throws Exception;
    class Rejected extends IOException {
        Rejected(int status) { super("Email provider returned HTTP " + status); }
    }
}

@Configuration(proxyBeanMethods=false)
@ConditionalOnProperty(name="cartpool.mail.enabled",havingValue="true")
class MailConfig {
    @Bean
    @ConditionalOnProperty(name="cartpool.mail.provider",havingValue="smtp",matchIfMissing=true)
    MailDelivery smtp(JavaMailSender mail, @Value("${cartpool.mail.from}") String from) {
        return (to,n) -> {
            var message=mail.createMimeMessage();
            var helper=new MimeMessageHelper(message,true,"UTF-8");
            helper.setValidateAddresses(true);
            helper.setFrom(from);
            helper.setTo(to);
            helper.setSubject(n.subject());
            helper.setText(n.text(),n.html());
            mail.send(message);
        };
    }

    @Bean
    @ConditionalOnProperty(name="cartpool.mail.provider",havingValue="brevo")
    MailDelivery brevo(ObjectMapper json, @Value("${cartpool.mail.from}") String from,
            @Value("${BREVO_API_KEY}") String key) {
        if (key.isBlank() || from.isBlank()) throw new IllegalArgumentException("Missing Brevo configuration");
        return new BrevoDelivery(json,from,key,URI.create("https://api.brevo.com/v3/smtp/email"));
    }
}

final class BrevoDelivery implements MailDelivery {
    private final ObjectMapper json;
    private final String from;
    private final String key;
    private final URI endpoint;
    private final HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();

    BrevoDelivery(ObjectMapper json,String from,String key,URI endpoint) {
        this.json=json;
        this.from=from;
        this.key=key;
        this.endpoint=endpoint;
    }

    public void send(String to,PoolNotice notice) throws IOException,InterruptedException {
        var body=Map.of("sender",Map.of("name","CartPool","email",from),
                "to",List.of(Map.of("email",to)), "subject",notice.subject(),
                "htmlContent",notice.html(),"textContent",notice.text());
        var request=HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(10))
                .header("Content-Type","application/json").header("api-key",key)
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build();
        var response=client.send(request,HttpResponse.BodyHandlers.discarding());
        int status=response.statusCode();
        if(status==201) return;
        if(status>=400 && status<500 && status!=408 && status!=429) throw new Rejected(status);
        throw new IOException("Email temporarily unavailable");
    }
}
