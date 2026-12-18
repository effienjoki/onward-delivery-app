package com.onward.delivery.deliveries;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class S3NotificationsTest {

    @Test
    void readsTheUploadedKey() throws Exception {
        String body = """
                {"Records": [{"eventName": "ObjectCreated:Put",
                  "s3": {"bucket": {"name": "onward-test-delivery-photos-1"},
                         "object": {"key": "deliveries/o-1/r-1.jpg", "size": 120345}}}]}
                """;
        assertEquals(List.of("deliveries/o-1/r-1.jpg"), S3Notifications.uploadedKeys(body));
    }

    @Test
    void decodesUrlEncodedKeys() throws Exception {
        String body = """
                {"Records": [{"s3": {"object": {"key": "deliveries/my+photo%281%29.jpg"}}}]}
                """;
        assertEquals(List.of("deliveries/my photo(1).jpg"), S3Notifications.uploadedKeys(body));
    }

    @Test
    void ignoresTheTestMessageS3SendsAtSetUp() throws Exception {
        String body = """
                {"Service": "Amazon S3", "Event": "s3:TestEvent", "Bucket": "onward-test-delivery-photos-1"}
                """;
        assertEquals(List.of(), S3Notifications.uploadedKeys(body));
    }
}
