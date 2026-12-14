package com.saga.payment.gateway;

import java.math.BigDecimal;
import java.util.UUID;

public record PaymentGatewayRequest(
        UUID orderId,
        String customerId,
        BigDecimal amount,
        String currency,
        String idempotencyKey
) {
}
