package com.cartpool.pool;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.regex.Pattern;

public final class OfferPatterns {
    private static final String MONEY = "(\\d{1,7}(?:\\.\\d{1,2})?)";
    private static final String ABOVE = "(?:(?:on|for|above|over|of|from|worth|minimum|min|spend|orders?|purchases?|value|at|least|and|more|or) )++";
    private static final Pattern SPEND = Pattern.compile(
            "(?:shop|spend|buy|order|purchase)\\s+(?:for |worth |above |of |at least )?" + MONEY
            + "\\+?\\s+(?:and )?(?:get |save |receive )?(?:flat )?" + MONEY + "(?: off| discount)?");
    private static final Pattern FLAT = Pattern.compile(
            "(?:get )?(?:flat )?" + MONEY + " (?:off|discount) " + ABOVE + MONEY + "\\+?");
    private static final Pattern PERCENT = Pattern.compile(
            "(?:get )?(\\d{1,3})\\s*% off " + ABOVE + MONEY +
            "\\+? (?:max(?:imum)?(?: discount)?(?: of)?|up to|upto|capped at) " + MONEY + "(?: off)?");

    private static final Pattern CAP_FIRST = Pattern.compile(
            "(?:get )?(\\d{1,3})\\s*% off (?:up to|upto|max) " + MONEY + " " + ABOVE + MONEY + "\\+?");

    // Only complete, deterministic rules enter the pricing engine.
    public static Offer coupon(String label, String text) {
        var rule = parse(text,1);
        if (rule == null) return null;
        return new Offer(label,rule.percent(),rule.minimumPaise(),rule.capPaise());
    }

    private static long paise(String value) {
        return new BigDecimal(value).movePointRight(2).longValueExact();
    }

    static Offer parse(String line, int position) {
        String clean = line.toLowerCase(Locale.ROOT)
                .replaceFirst("^(?:coupon|offer)\\s*\\d+\\s*[:-]\\s*", "")
                .replaceAll("(?<=\\d),(?=\\d{2,3}(?:\\D|$))", "")
                .replaceAll("₹|\\b(?:inr|rs\\.?)\\s*", "")
                .replaceAll("[,:;!-]", " ").replaceAll("\\s+"," ").strip();
        var capFirst = CAP_FIRST.matcher(clean);
        if (capFirst.matches() && Integer.parseInt(capFirst.group(1)) > 0)
            return checked("Offer " + position,Integer.parseInt(capFirst.group(1)),
                    paise(capFirst.group(3)),paise(capFirst.group(2)));
        var spend = SPEND.matcher(clean);
        var flat = FLAT.matcher(clean);
        var percent = PERCENT.matcher(clean);
        String code = "Offer " + position;
        if (spend.matches()) return checked(code,0,paise(spend.group(1)),paise(spend.group(2)));
        if (flat.matches()) return checked(code,0,paise(flat.group(2)),paise(flat.group(1)));
        if (percent.matches() && Integer.parseInt(percent.group(1))>0) return checked(code,Integer.parseInt(percent.group(1)),
                paise(percent.group(2)),paise(percent.group(3)));
        return null;
    }

    static Offer checked(String code, int percent, long minimum, long amount) {
        if (percent<0 || percent>100 || minimum<0 || minimum>100_000_000 || amount<1 || amount>100_000_000)
            return null;
        return new Offer(code,percent==0?null:percent,minimum,amount);
    }
}
