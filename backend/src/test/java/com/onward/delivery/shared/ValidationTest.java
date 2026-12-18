package com.onward.delivery.shared;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ValidationTest {

    @Test
    void acceptsANormalAddressAndTidiesSpaces() throws Exception {
        JsonNode body = Json.MAPPER.readTree("{\"deliveryAddress\": \"  12 Oxford St,   Flat 3B  \"}");
        assertEquals("12 Oxford St, Flat 3B", Validation.text(body, "deliveryAddress", 300));
    }

    @Test
    void acceptsLettersFromOtherLanguages() throws Exception {
        JsonNode body = Json.MAPPER.readTree("{\"deliveryAddress\": \"Müllerstraße 5, Zürich\"}");
        assertEquals("Müllerstraße 5, Zürich", Validation.text(body, "deliveryAddress", 300));
    }

    @Test
    void refusesMissingOrBlankFields() throws Exception {
        assertThrows(BadRequestException.class, () -> Validation.text(Json.MAPPER.readTree("{}"), "description", 200));
        assertThrows(BadRequestException.class,
                () -> Validation.text(Json.MAPPER.readTree("{\"description\": \"   \"}"), "description", 200));
        assertThrows(BadRequestException.class,
                () -> Validation.text(Json.MAPPER.readTree("{\"description\": 42}"), "description", 200));
    }

    @Test
    void refusesTextThatIsTooLong() throws Exception {
        JsonNode body = Json.MAPPER.readTree("{\"description\": \"" + "a".repeat(201) + "\"}");
        assertThrows(BadRequestException.class, () -> Validation.text(body, "description", 200));
    }

    @Test
    void refusesCharactersThatCouldBreakEventsOrEmails() throws Exception {
        assertThrows(BadRequestException.class,
                () -> Validation.text(Json.MAPPER.readTree("{\"description\": \"a \\\"quoted\\\" box\"}"), "description", 200));
        assertThrows(BadRequestException.class,
                () -> Validation.text(Json.MAPPER.readTree("{\"description\": \"back\\\\slash\"}"), "description", 200));
        assertThrows(BadRequestException.class,
                () -> Validation.text(Json.MAPPER.readTree("{\"description\": \"<script>\"}"), "description", 200));
    }

    @Test
    void recognisesUuids() {
        assertTrue(Validation.isUuid("3f2b1c9e-8d4a-4f6e-9b7a-1c2d3e4f5a6b"));
        assertFalse(Validation.isUuid("not-a-uuid"));
        assertFalse(Validation.isUuid("3f2b1c9e-8d4a-4f6e-9b7a-1c2d3e4f5a6b\" or sub = \"x"));
        assertFalse(Validation.isUuid(null));
    }
}
