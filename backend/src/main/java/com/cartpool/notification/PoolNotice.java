package com.cartpool.notification;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.springframework.web.util.HtmlUtils;

public record PoolNotice(UUID communityId, UUID poolId, String community, String restaurant,
                         Instant deadline, long feePaise, int offers, String state, String url) {
    private static final DateTimeFormatter TIME = DateTimeFormatter
            .ofPattern("EEE, d MMM uuuu 'at' h:mm a 'IST'", Locale.ENGLISH).withZone(ZoneId.of("Asia/Kolkata"));

    String subject() {
        return ("New group order · " + restaurant + " · " + community).replaceAll("[\\p{Cntrl}]+"," ");
    }

    private String info() {
        return "Estimated fees for the entire order ₹" + java.math.BigDecimal.valueOf(feePaise,2).toPlainString()
                + " · " + offers + (offers==1 ? " offer" : " offers") + " to compare";
    }

    String text() {
        return subject()+"\nAdd your items before "+TIME.format(deadline)+".\n"+info()
                +"\nJoin now: "+url+"\nSign in with your community account. Opening this link does not commit you to an order.";
    }

    String html() {
        return """
            <div style="background:#f4f7ed;padding:24px;font:16px/1.55 Arial,sans-serif;color:#133e31">
              <div style="max-width:500px;background:#fffef9;padding:28px;margin:auto;border-radius:20px">
                <strong style="color:#087752;font-size:22px">CartPool</strong>
                <p>New group order in %s</p><h1 style="font-size:26px">%s</h1>
                <p>Add your items before<br><strong>%s</strong></p>
                <p>%s</p>
                <a style="display:inline-block;background:#087752;color:white;padding:12px 24px;border-radius:25px;text-decoration:none" href="%s">Join now</a>
                <p style="color:#53675f;font-size:14px">Use your community account. Opening the link does not add items or place an order. Manage email alerts in My account.</p>
              </div>
            </div>
            """.formatted(HtmlUtils.htmlEscape(community),HtmlUtils.htmlEscape(restaurant),
                TIME.format(deadline), info(), HtmlUtils.htmlEscape(url));
    }
}
