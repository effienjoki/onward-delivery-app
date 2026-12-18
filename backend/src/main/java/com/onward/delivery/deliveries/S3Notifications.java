package com.onward.delivery.deliveries;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.onward.delivery.shared.Json;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Reads the object keys out of an S3 "object created" notification. */
final class S3Notifications {

    private S3Notifications() {
    }

    /**
     * @return the uploaded keys, or an empty list for the test message S3
     *         sends once when the notification is first set up
     */
    static List<String> uploadedKeys(String messageBody) throws JsonProcessingException {
        JsonNode body = Json.MAPPER.readTree(messageBody);
        if (body == null || "s3:TestEvent".equals(body.path("Event").asText())) {
            return List.of();
        }
        List<String> keys = new ArrayList<>();
        for (JsonNode record : body.path("Records")) {
            String rawKey = record.path("s3").path("object").path("key").asText(null);
            if (rawKey != null) {
                // S3 sends keys URL-encoded (a space arrives as "+").
                keys.add(URLDecoder.decode(rawKey, StandardCharsets.UTF_8));
            }
        }
        return keys;
    }
}
