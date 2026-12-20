package com.cartpool.pool;

import com.cartpool.pricing.PricingService;
import com.cartpool.pricing.Quote;
import com.cartpool.pricing.QuoteRequest.Member;
import java.util.List;
import java.util.stream.IntStream;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

// A finite set of read-only examples. No user, pool, notification or payment records.
@RestController
public class DemoController {
    private static final long DELIVERY = 6000;
    private static final List<Offer> OFFERS = List.of(
            new Offer("FLAT100", null, 34900L, 10000L),
            new Offer("SAVE25", 25, 50000L, 20000L));

    record Dish(String name, long price) {}
    record Example(List<Integer> selected, long items, Offer.Comparison comparison, Quote quote) {}
    record Restaurant(String name, List<Dish> menu, List<Example> examples) {}

    private final List<Restaurant> restaurants;

    public DemoController(PricingService pricing) {
        restaurants = List.of(
                restaurant(pricing, "Dosa Garden", List.of(new Dish("Masala dosa", 18000),
                        new Dish("Paneer dosa", 22000), new Dish("Filter coffee", 6000))),
                restaurant(pricing, "Pizza Corner", List.of(new Dish("Margherita", 25000),
                        new Dish("Veggie pizza", 29000), new Dish("Garlic bread", 12000))));
    }

    @GetMapping("/api/demo")
    List<Restaurant> preview() {
        return restaurants;
    }

    private Restaurant restaurant(PricingService pricing, String name, List<Dish> menu) {
        var examples = new java.util.ArrayList<Example>();
        // Each dish can be selected once. Price every non-empty subset with and without Arjun.
        for (int mask = 1; mask < (1 << menu.size()); mask++) {
            int selection = mask;
            var selected = IntStream.range(0, menu.size()).filter(i -> (selection & (1 << i)) != 0)
                    .boxed().toList();
            long items = selected.stream().mapToLong(i -> menu.get(i).price()).sum();
            var you = member(items);
            var arjun = member(menu.getFirst().price());
            for (var members : List.of(List.of(you), List.of(you, arjun))) {
                long subtotal = members.stream().mapToLong(Member::itemsPaise).sum();
                var best = Offer.compare(OFFERS, subtotal);
                examples.add(new Example(selected, items, best,
                        pricing.split(members, DELIVERY, best.discountPaise())));
            }
        }
        return new Restaurant(name, menu, List.copyOf(examples));
    }

    private Member member(long items) {
        // The same offers and delivery charge also apply when ordering alone.
        return new Member(items, items + DELIVERY - Offer.compare(OFFERS, items).discountPaise());
    }
}