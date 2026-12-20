package com.cartpool.pricing;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/quotes")
public class QuoteController {
    private final PricingService pricing;

    public QuoteController(PricingService pricing) {
        this.pricing = pricing;
    }

    @PostMapping
    public Quote calculate(@Valid @RequestBody QuoteRequest request) {
        return pricing.calculate(request);
    }
}
