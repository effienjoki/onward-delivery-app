package com.onward.delivery.deliveries;

/** The states a delivery moves through in the deliveries table. */
public final class DeliveryStatus {

    public static final String AWAITING_PHOTO = "AWAITING_PHOTO";
    public static final String DELIVERED = "DELIVERED";

    private DeliveryStatus() {
    }
}
