package com.saga.payment.service;

import com.saga.common.events.EventEnvelope;
import com.saga.payment.dto.InventoryReservedPayload;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    public void processInventoryReserved(EventEnvelope<InventoryReservedPayload> event) {
        log.info("Received INVENTORY_RESERVED eventId={} orderId={} amount={} {}",
                event.eventId(),
                event.orderId(),
                event.payload().amount(),
                event.payload().currency());
    }
}
