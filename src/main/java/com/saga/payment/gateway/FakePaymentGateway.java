package com.saga.payment.gateway;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;

@Slf4j
@Component
@RequiredArgsConstructor
@EnableConfigurationProperties(PaymentGatewayProperties.class)
public class FakePaymentGateway implements PaymentGateway {

    private final PaymentGatewayProperties properties;
    private final ConcurrentHashMap<String, PaymentGatewayResult> results = new ConcurrentHashMap<>();
    private final AtomicLong transactionSequence = new AtomicLong(1000);

    @Override
    public PaymentGatewayResult charge(PaymentGatewayRequest request) {
        String key = resolveIdempotencyKey(request);
        // computeIfAbsent locks per-key bin so concurrent retries never execute two independent charges
        return results.computeIfAbsent(key, k -> executeCharge(request, k));
    }

    private String resolveIdempotencyKey(PaymentGatewayRequest request) {
        if (request.idempotencyKey() != null && !request.idempotencyKey().isBlank()) {
            return request.idempotencyKey();
        }
        return "order-" + request.orderId();
    }

    private PaymentGatewayResult executeCharge(PaymentGatewayRequest request, String idempotencyKey) {
        long delayMs = properties.getDelayMs();
        long timeoutMs = properties.getTimeoutMs();

        if (delayMs > 0) {
            boolean timedOut = timeoutMs > 0 && delayMs > timeoutMs;
            long sleepMs = timedOut ? timeoutMs : delayMs;
            try {
                Thread.sleep(sleepMs);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                log.warn("Payment gateway interrupted for orderId={}, idempotencyKey={}",
                        request.orderId(), idempotencyKey);
                return PaymentGatewayResult.unknown("Payment gateway interrupted");
            }
            if (timedOut) {
                log.warn("Payment gateway timed out after {} ms for orderId={}, idempotencyKey={}",
                        timeoutMs, request.orderId(), idempotencyKey);
                return PaymentGatewayResult.unknown("Payment gateway timed out after " + timeoutMs + " ms");
            }
        }

        return switch (properties.getMode()) {
            case ALWAYS_SUCCEED -> succeed(request, idempotencyKey);
            case ALWAYS_FAIL -> decline(request, idempotencyKey, "Payment declined by gateway (ALWAYS_FAIL)");
            case RANDOM -> evaluateRandom(request, idempotencyKey);
            case SELECTIVE -> evaluateSelective(request, idempotencyKey);
        };
    }

    private PaymentGatewayResult evaluateRandom(PaymentGatewayRequest request, String idempotencyKey) {
        int failurePercentage = Math.clamp(properties.getFailurePercentage(), 0, 100);
        if (ThreadLocalRandom.current().nextInt(100) < failurePercentage) {
            return decline(request, idempotencyKey, "Payment declined by gateway (RANDOM)");
        }
        return succeed(request, idempotencyKey);
    }

    private PaymentGatewayResult evaluateSelective(PaymentGatewayRequest request, String idempotencyKey) {
        List<String> failedCustomers = properties.getFailedCustomerIds();
        if (failedCustomers != null && request.customerId() != null
                && failedCustomers.contains(request.customerId())) {
            return decline(request, idempotencyKey,
                    "Payment declined for customer " + request.customerId());
        }

        BigDecimal minFailureAmount = properties.getMinimumFailureAmount();
        if (minFailureAmount != null && request.amount() != null
                && request.amount().compareTo(minFailureAmount) >= 0) {
            return decline(request, idempotencyKey,
                    "Payment declined: amount " + request.amount() + " >= " + minFailureAmount);
        }

        return succeed(request, idempotencyKey);
    }

    private PaymentGatewayResult succeed(PaymentGatewayRequest request, String idempotencyKey) {
        String txnId = "TXN-" + transactionSequence.incrementAndGet();
        log.info("FakePaymentGateway charged orderId={} amount={} {} txnId={} key={}",
                request.orderId(), request.amount(), request.currency(), txnId, idempotencyKey);
        return PaymentGatewayResult.success(txnId);
    }

    private PaymentGatewayResult decline(PaymentGatewayRequest request, String idempotencyKey, String reason) {
        log.info("FakePaymentGateway declined orderId={} amount={} {} reason='{}' key={}",
                request.orderId(), request.amount(), request.currency(), reason, idempotencyKey);
        return PaymentGatewayResult.declined(reason);
    }
}
