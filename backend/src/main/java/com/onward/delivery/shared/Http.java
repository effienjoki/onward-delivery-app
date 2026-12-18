package com.onward.delivery.shared;

import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPEvent;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

/** Reads API requests and builds API responses. CORS headers are added by the API itself. */
public final class Http {

    private static final Map<String, String> JSON_HEADERS = Map.of("Content-Type", "application/json");

    private Http() {
    }

    public static APIGatewayV2HTTPResponse json(int statusCode, Object body) {
        try {
            return APIGatewayV2HTTPResponse.builder()
                    .withStatusCode(statusCode)
                    .withHeaders(JSON_HEADERS)
                    .withBody(Json.MAPPER.writeValueAsString(body))
                    .build();
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not write response", e);
        }
    }

    public static APIGatewayV2HTTPResponse error(int statusCode, String message) {
        return json(statusCode, Map.of("message", message));
    }

    /** The request body as a JSON object, or BadRequestException if it is missing or not JSON. */
    public static JsonNode jsonBody(APIGatewayV2HTTPEvent event) {
        String body = event.getBody();
        if (body == null || body.isBlank()) {
            throw new BadRequestException("Request body is required");
        }
        if (event.getIsBase64Encoded()) {
            body = new String(Base64.getDecoder().decode(body), StandardCharsets.UTF_8);
        }
        try {
            JsonNode node = Json.MAPPER.readTree(body);
            if (node == null || !node.isObject()) {
                throw new BadRequestException("Request body must be a JSON object");
            }
            return node;
        } catch (JsonProcessingException e) {
            throw new BadRequestException("Request body is not valid JSON");
        }
    }
}
