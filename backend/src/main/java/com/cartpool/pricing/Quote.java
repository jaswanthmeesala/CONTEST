package com.cartpool.pricing;

import java.util.List;

public record Quote(long subtotalPaise, long discountPaise, long totalPaise,
                    Long savingsPaise, List<Share> shares) {
    public record Share(long discountPaise, long feePaise, long duePaise, Long savingsPaise) {}
}
