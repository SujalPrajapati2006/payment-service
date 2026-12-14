package com.saga.payment.gateway;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@ConfigurationProperties(prefix = "payment.gateway")
public class PaymentGatewayProperties {

    public enum Mode {
        ALWAYS_SUCCEED,
        ALWAYS_FAIL,
        RANDOM,
        SELECTIVE
    }

    private Mode mode = Mode.ALWAYS_SUCCEED;

    private int failurePercentage = 20;

    private long delayMs = 0;

    private long timeoutMs = 3000;

    private List<String> failedCustomerIds = new ArrayList<>();

    private BigDecimal minimumFailureAmount;
}
