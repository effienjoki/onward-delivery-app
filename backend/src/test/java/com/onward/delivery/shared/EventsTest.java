package com.onward.delivery.shared;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EventsTest {

    private static final String ORDER_PLACED = """
            {"version": "0", "id": "e1", "detail-type": "OrderPlaced", "source": "onward.orders",
             "detail": {"orderId": "o-1", "customerId": "c-1", "description": "Shoes"}}
            """;

    @Test
    void readsTheDetailOfAnEventBridgeEvent() throws Exception {
        JsonNode detail = Events.detail(ORDER_PLACED);
        assertEquals("o-1", Events.text(detail, "orderId"));
        assertEquals("Shoes", Events.text(detail, "description"));
    }

    @Test
    void refusesMessagesThatAreNotEvents() {
        assertThrows(IllegalArgumentException.class, () -> Events.detail("{\"hello\": \"world\"}"));
    }

    @Test
    void refusesEventsWithAMissingField() throws Exception {
        JsonNode detail = Events.detail(ORDER_PLACED);
        assertThrows(IllegalArgumentException.class, () -> Events.text(detail, "deliveryAddress"));
    }
}
