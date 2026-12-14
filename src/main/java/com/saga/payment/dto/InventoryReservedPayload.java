package com.saga.payment.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record InventoryReservedPayload(
        UUID orderId,
        String customerId,
        BigDecimal amount,
        String currency,
        List<ReservedItem> reservations
) {

    public record ReservedItem(String productId, int quantity) {
    }
}
