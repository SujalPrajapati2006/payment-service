package com.saga.payment.consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.saga.common.events.EventEnvelope;
import com.saga.common.events.EventType;
import com.saga.payment.dto.InventoryReservedPayload;
import com.saga.payment.service.PaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class InventoryEventConsumerTest {

    @Mock
    private PaymentService paymentService;

    private ObjectMapper objectMapper;
    private InventoryEventConsumer consumer;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        consumer = new InventoryEventConsumer(objectMapper, paymentService);
    }

    @Test
    void processesInventoryReservedEvent() throws Exception {
        UUID eventId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        InventoryReservedPayload payload = new InventoryReservedPayload(
                orderId,
                "customer-101",
                new BigDecimal("2500.00"),
                "INR",
                List.of(new InventoryReservedPayload.ReservedItem("PROD-1", 5))
        );
        EventEnvelope<InventoryReservedPayload> envelope = new EventEnvelope<>(
                eventId,
                EventType.INVENTORY_RESERVED,
                orderId,
                Instant.parse("2026-12-14T10:00:00Z"),
                payload
        );

        consumer.onInventoryEvent(objectMapper.writeValueAsString(envelope));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<EventEnvelope<InventoryReservedPayload>> captor =
                ArgumentCaptor.forClass(EventEnvelope.class);
        verify(paymentService).processInventoryReserved(captor.capture());

        EventEnvelope<InventoryReservedPayload> captured = captor.getValue();
        assertThat(captured.eventId()).isEqualTo(eventId);
        assertThat(captured.eventType()).isEqualTo(EventType.INVENTORY_RESERVED);
        assertThat(captured.orderId()).isEqualTo(orderId);
        assertThat(captured.payload().customerId()).isEqualTo("customer-101");
        assertThat(captured.payload().amount()).isEqualByComparingTo("2500.00");
        assertThat(captured.payload().currency()).isEqualTo("INR");
        assertThat(captured.payload().reservations()).hasSize(1);
    }

    @Test
    void ignoresInventoryFailedEvent() throws Exception {
        EventEnvelope<Object> envelope = new EventEnvelope<>(
                UUID.randomUUID(),
                EventType.INVENTORY_FAILED,
                UUID.randomUUID(),
                Instant.now(),
                java.util.Map.of("reason", "Out of stock")
        );

        consumer.onInventoryEvent(objectMapper.writeValueAsString(envelope));

        verifyNoInteractions(paymentService);
    }

    @Test
    void throwsIllegalArgumentExceptionOnMalformedJson() {
        assertThatThrownBy(() -> consumer.onInventoryEvent("{not-json"))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(paymentService);
    }

    @Test
    void throwsIllegalArgumentExceptionOnMissingEnvelopeFields() {
        assertThatThrownBy(() -> consumer.onInventoryEvent("{\"eventType\":\"INVENTORY_RESERVED\"}"))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(paymentService);
    }
}
