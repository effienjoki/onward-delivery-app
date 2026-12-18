package com.onward.delivery.deliveries;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PhotoKeyTest {

    private static final String ORDER = "3f2b1c9e-8d4a-4f6e-9b7a-1c2d3e4f5a6b";
    private static final String RIDER = "9275d4c4-6011-705f-bb8a-0318795990a9";

    @Test
    void buildsTheKeyFromOrderAndRider() {
        assertEquals("deliveries/" + ORDER + "/" + RIDER + ".jpg", new PhotoKey(ORDER, RIDER).value());
    }

    @Test
    void readsAKeyBack() {
        assertEquals(Optional.of(new PhotoKey(ORDER, RIDER)), PhotoKey.parse(new PhotoKey(ORDER, RIDER).value()));
    }

    @Test
    void ignoresKeysWeDidNotCreate() {
        for (String key : List.of(
                "other/" + ORDER + "/" + RIDER + ".jpg",
                "deliveries/" + ORDER + "/" + RIDER + ".png",
                "deliveries/not-an-order/" + RIDER + ".jpg",
                "deliveries/" + ORDER + "/extra/" + RIDER + ".jpg",
                "deliveries/" + ORDER)) {
            assertTrue(PhotoKey.parse(key).isEmpty(), key);
        }
    }
}
