package com.saga.payment.gateway;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

class FakePaymentGatewayTest {

    @Test
    void alwaysSucceedAndIdempotentAcrossRetries() {
        PaymentGatewayProperties props = new PaymentGatewayProperties();
        props.setMode(PaymentGatewayProperties.Mode.ALWAYS_SUCCEED);
        FakePaymentGateway gateway = new FakePaymentGateway(props);

        UUID orderId = UUID.randomUUID();
        PaymentGatewayRequest request = new PaymentGatewayRequest(
                orderId, "customer-1", new BigDecimal("49.99"), "USD", "order-" + orderId);

        PaymentGatewayResult first = gateway.charge(request);
        PaymentGatewayResult second = gateway.charge(request);

        assertThat(first.isSuccessful()).isTrue();
        assertThat(first.outcome()).isEqualTo(PaymentGatewayOutcome.SUCCESS);
        assertThat(first.transactionId()).startsWith("TXN-");
        assertThat(second).isEqualTo(first);
    }

    @Test
    void alwaysFailReturnsDeclined() {
        PaymentGatewayProperties props = new PaymentGatewayProperties();
        props.setMode(PaymentGatewayProperties.Mode.ALWAYS_FAIL);
        FakePaymentGateway gateway = new FakePaymentGateway(props);

        UUID orderId = UUID.randomUUID();
        PaymentGatewayResult result = gateway.charge(new PaymentGatewayRequest(
                orderId, "customer-1", new BigDecimal("10.00"), "USD", "order-" + orderId));

        assertThat(result.isSuccessful()).isFalse();
        assertThat(result.outcome()).isEqualTo(PaymentGatewayOutcome.DECLINED);
        assertThat(result.transactionId()).isNull();
        assertThat(result.failureReason()).isNotBlank();
    }

    @Test
    void selectiveFailsForConfiguredCustomerOrAmount() {
        PaymentGatewayProperties props = new PaymentGatewayProperties();
        props.setMode(PaymentGatewayProperties.Mode.SELECTIVE);
        props.setFailedCustomerIds(List.of("customer-101"));
        props.setMinimumFailureAmount(new BigDecimal("10000"));
        FakePaymentGateway gateway = new FakePaymentGateway(props);

        UUID order1 = UUID.randomUUID();
        PaymentGatewayResult byCustomer = gateway.charge(new PaymentGatewayRequest(
                order1, "customer-101", new BigDecimal("50.00"), "USD", "order-" + order1));
        assertThat(byCustomer.outcome()).isEqualTo(PaymentGatewayOutcome.DECLINED);

        UUID order2 = UUID.randomUUID();
        PaymentGatewayResult byAmount = gateway.charge(new PaymentGatewayRequest(
                order2, "customer-2", new BigDecimal("10000.00"), "USD", "order-" + order2));
        assertThat(byAmount.outcome()).isEqualTo(PaymentGatewayOutcome.DECLINED);

        UUID order3 = UUID.randomUUID();
        PaymentGatewayResult ok = gateway.charge(new PaymentGatewayRequest(
                order3, "customer-2", new BigDecimal("99.99"), "USD", "order-" + order3));
        assertThat(ok.outcome()).isEqualTo(PaymentGatewayOutcome.SUCCESS);
    }

    @Test
    void timeoutReturnsUnknownOutcome() {
        PaymentGatewayProperties props = new PaymentGatewayProperties();
        props.setMode(PaymentGatewayProperties.Mode.ALWAYS_SUCCEED);
        props.setDelayMs(50);
        props.setTimeoutMs(10);
        FakePaymentGateway gateway = new FakePaymentGateway(props);

        UUID orderId = UUID.randomUUID();
        PaymentGatewayResult result = gateway.charge(new PaymentGatewayRequest(
                orderId, "customer-1", new BigDecimal("25.00"), "USD", "order-" + orderId));

        assertThat(result.isSuccessful()).isFalse();
        assertThat(result.outcome()).isEqualTo(PaymentGatewayOutcome.UNKNOWN);
        assertThat(result.failureReason()).contains("timed out");
    }

    @Test
    void concurrentRequestsWithSameIdempotencyKeyExecuteOnlyOnce() throws Exception {
        PaymentGatewayProperties props = new PaymentGatewayProperties();
        props.setMode(PaymentGatewayProperties.Mode.ALWAYS_SUCCEED);
        props.setDelayMs(20);
        FakePaymentGateway gateway = new FakePaymentGateway(props);

        UUID orderId = UUID.randomUUID();
        PaymentGatewayRequest request = new PaymentGatewayRequest(
                orderId, "customer-1", new BigDecimal("75.00"), "USD", "order-" + orderId);

        int threads = 8;
        CountDownLatch startLatch = new CountDownLatch(1);
        Set<String> txnIds = ConcurrentHashMap.newKeySet();

        try (ExecutorService executor = Executors.newFixedThreadPool(threads)) {
            List<Callable<PaymentGatewayResult>> tasks = java.util.stream.IntStream.range(0, threads)
                    .<Callable<PaymentGatewayResult>>mapToObj(i -> () -> {
                        startLatch.await();
                        return gateway.charge(request);
                    })
                    .toList();

            List<Future<PaymentGatewayResult>> futures = tasks.stream().map(executor::submit).toList();
            startLatch.countDown();
            for (Future<PaymentGatewayResult> future : futures) {
                txnIds.add(future.get().transactionId());
            }
        }

        assertThat(txnIds).hasSize(1);
    }
}
