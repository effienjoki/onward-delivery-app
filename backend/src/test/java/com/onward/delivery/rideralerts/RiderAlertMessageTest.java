package com.onward.delivery.rideralerts;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class RiderAlertMessageTest {

    @Test
    void tellsRidersWhatAndWhere() {
        String body = RiderAlertMessage.body("o-1", "Box of shoes", "12 Oxford St");
        assertTrue(body.contains("o-1"));
        assertTrue(body.contains("Box of shoes"));
        assertTrue(body.contains("12 Oxford St"));
        assertTrue(RiderAlertMessage.SUBJECT.length() <= 100, "SNS email subjects must be at most 100 characters");
    }
}
