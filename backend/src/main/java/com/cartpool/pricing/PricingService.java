package com.cartpool.pricing;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;
import org.springframework.stereotype.Service;

@Service
public class PricingService {
    public Quote calculate(QuoteRequest request) {
        var members = request.members();
        long subtotal = members.stream().mapToLong(QuoteRequest.Member::itemsPaise).sum();
        var coupon = request.coupon();
        long discount = coupon == null ? 0 : coupon.discount(subtotal);

        return split(members,request.feePaise(),discount);
    }

    public Quote split(List<QuoteRequest.Member> members,long fees,long discount) {
        int count = members.size();
        long subtotal = members.stream().mapToLong(QuoteRequest.Member::itemsPaise).sum();
        if (subtotal<=0 || discount<0 || discount>subtotal || fees<0) throw new IllegalArgumentException();
        long[] discounts = allocateDiscount(members, subtotal, discount);
        List<Quote.Share> shares = new ArrayList<>();
        Long savings = 0L;
        for (int i = 0; i < count; i++) {
            var member = members.get(i);
            long fee = fees / count + (i < fees % count ? 1 : 0);
            long due = member.itemsPaise() - discounts[i] + fee;
            Long saved = member.soloTotalPaise() == null ? null : member.soloTotalPaise() - due;
            shares.add(new Quote.Share(discounts[i], fee, due, saved));
            savings = savings == null || saved == null ? null : savings + saved;
        }
        return new Quote(subtotal, discount, subtotal - discount + fees,
                savings, List.copyOf(shares));
    }

    // Largest remainder method. Input order breaks ties between equal fractions.
    private long[] allocateDiscount(List<QuoteRequest.Member> members, long subtotal, long discount) {
        long[] allocated = new long[members.size()];
        long[] remainder = new long[members.size()];
        long left = discount;
        for (int i = 0; i < members.size(); i++) {
            long numerator = Math.multiplyExact(members.get(i).itemsPaise(), discount);
            allocated[i] = numerator / subtotal;
            remainder[i] = numerator % subtotal;
            left -= allocated[i];
        }
        IntStream.range(0, members.size()).boxed()
                .sorted(Comparator.<Integer>comparingLong(i -> remainder[i]).reversed())
                .limit(left)
                .forEach(i -> allocated[i]++);
        return allocated;
    }
}
