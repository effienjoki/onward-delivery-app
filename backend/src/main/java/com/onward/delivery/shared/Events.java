package com.onward.delivery.shared;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * Reads the EventBridge events (OrderPlaced, OrderDelivered) that rules put
 * on our queues. The SQS message body is the whole event; our data is in
 * its "detail" field, shaped by the pipe's InputTemplate in template.yaml.
 */
public final class Events {

    private Events() {
    }

    public static JsonNode detail(String sqsBody) throws JsonProcessingException {
        JsonNode event = Json.MAPPER.readTree(sqsBody);
        JsonNode detail = event == null ? null : event.get("detail");
        if (detail == null || !detail.isObject()) {
            throw new IllegalArgumentException("Message is not an EventBridge event with a detail object");
        }
        return detail;
    }

    public static String text(JsonNode detail, String field) {
        JsonNode node = detail.get(field);
        if (node == null || !node.isTextual() || node.asText().isBlank()) {
            throw new IllegalArgumentException("Event detail is missing " + field);
        }
        return node.asText();
    }
}
