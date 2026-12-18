package com.onward.delivery.customeralerts;

/** The email a customer receives once their order is delivered. */
final class DeliveredEmail {

    static final String SUBJECT = "Your Onward order has been delivered";

    private DeliveredEmail() {
    }

    static String body(String orderId, String description, String deliveredAt) {
        return """
                Good news: your order has been delivered.

                Order:      %s
                Item:       %s
                Delivered:  %s (UTC)

                Our rider took a photo at the door as proof of delivery.

                Thank you for ordering with Onward Logistics.
                """.formatted(orderId, description, deliveredAt);
    }
}
