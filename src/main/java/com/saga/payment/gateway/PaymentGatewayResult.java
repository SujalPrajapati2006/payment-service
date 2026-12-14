package com.saga.payment.gateway;

public record PaymentGatewayResult(
        PaymentGatewayOutcome outcome,
        String transactionId,
        String failureReason
) {

    public boolean isSuccessful() {
        return outcome == PaymentGatewayOutcome.SUCCESS;
    }

    public static PaymentGatewayResult success(String transactionId) {
        return new PaymentGatewayResult(PaymentGatewayOutcome.SUCCESS, transactionId, null);
    }

    public static PaymentGatewayResult declined(String failureReason) {
        return new PaymentGatewayResult(PaymentGatewayOutcome.DECLINED, null, failureReason);
    }

    public static PaymentGatewayResult unknown(String failureReason) {
        return new PaymentGatewayResult(PaymentGatewayOutcome.UNKNOWN, null, failureReason);
    }
}
