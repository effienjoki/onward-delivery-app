package com.onward.delivery.rideralerts;

/** The email every rider receives when a new order is placed. */
final class RiderAlertMessage {

    static final String SUBJECT = "Onward: new order ready for delivery";

    private RiderAlertMessage() {
    }

    static String body(String orderId, String description, String deliveryAddress) {
        return """
                A new order is waiting for a rider.

                Order:    %s
                Item:     %s
                Deliver:  %s

                Sign in to the Onward website, open Deliveries, and upload the \
                proof-of-delivery photo when you hand it over.
                """.formatted(orderId, description, deliveryAddress);
    }
}
