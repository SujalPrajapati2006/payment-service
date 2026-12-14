package com.saga.payment.gateway;

public interface PaymentGateway {

    PaymentGatewayResult charge(PaymentGatewayRequest request);
}
