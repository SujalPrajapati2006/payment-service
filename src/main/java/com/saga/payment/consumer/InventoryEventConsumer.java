package com.saga.payment.consumer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.saga.common.events.EventEnvelope;
import com.saga.common.events.EventType;
import com.saga.common.events.Topics;
import com.saga.payment.dto.InventoryReservedPayload;
import com.saga.payment.service.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class InventoryEventConsumer {

    private static final TypeReference<EventEnvelope<JsonNode>> ENVELOPE_TYPE = new TypeReference<>() {};

    private final ObjectMapper objectMapper;
    private final PaymentService paymentService;

    @KafkaListener(
            topics = Topics.INVENTORY_EVENTS,
            groupId = "${spring.kafka.consumer.group-id:payment-service-group}"
    )
    public void onInventoryEvent(String message) {
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("Received empty message on " + Topics.INVENTORY_EVENTS);
        }

        EventEnvelope<JsonNode> envelope = parseEnvelope(message);
        if (envelope.eventId() == null || envelope.eventType() == null || envelope.orderId() == null) {
            throw new IllegalArgumentException("Missing required envelope fields (eventId, eventType, or orderId)");
        }

        if (envelope.eventType() != EventType.INVENTORY_RESERVED) {
            log.debug("Ignoring eventType={} eventId={} orderId={}",
                    envelope.eventType(), envelope.eventId(), envelope.orderId());
            return;
        }

        InventoryReservedPayload payload = parseInventoryReservedPayload(envelope.payload());
        EventEnvelope<InventoryReservedPayload> inventoryReservedEvent = new EventEnvelope<>(
                envelope.eventId(),
                envelope.eventType(),
                envelope.orderId(),
                envelope.occurredAt(),
                payload
        );

        paymentService.processInventoryReserved(inventoryReservedEvent);
    }

    private EventEnvelope<JsonNode> parseEnvelope(String message) {
        try {
            return objectMapper.readValue(message, ENVELOPE_TYPE);
        } catch (JsonProcessingException ex) {
            log.error("Malformed JSON received on topic={}, routing to DLT", Topics.INVENTORY_EVENTS, ex);
            throw new IllegalArgumentException("Malformed JSON event", ex);
        }
    }

    private InventoryReservedPayload parseInventoryReservedPayload(JsonNode payloadNode) {
        if (payloadNode == null || payloadNode.isNull()) {
            throw new IllegalArgumentException("Missing payload for INVENTORY_RESERVED event");
        }
        try {
            return objectMapper.treeToValue(payloadNode, InventoryReservedPayload.class);
        } catch (JsonProcessingException ex) {
            log.error("Invalid INVENTORY_RESERVED payload, routing to DLT", ex);
            throw new IllegalArgumentException("Invalid INVENTORY_RESERVED payload", ex);
        }
    }
}
