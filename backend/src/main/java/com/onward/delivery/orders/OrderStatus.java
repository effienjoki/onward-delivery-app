package com.onward.delivery.orders;

/** The states an order moves through in the orders table. */
public final class OrderStatus {

    public static final String PLACED = "PLACED";
    public static final String DELIVERED = "DELIVERED";

    private OrderStatus() {
    }
}
