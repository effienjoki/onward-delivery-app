package com.onward.delivery.deliveries;

import com.onward.delivery.shared.Validation;

import java.util.Optional;

/**
 * Where a delivery photo is stored in S3: deliveries/{orderId}/{riderId}.jpg
 *
 * The key itself records which order and which rider, so when S3 reports a
 * new photo, the delivery can be completed without any other lookup.
 */
public record PhotoKey(String orderId, String riderId) {

    private static final String FOLDER = "deliveries";
    private static final String EXTENSION = ".jpg";

    public String value() {
        return FOLDER + "/" + orderId + "/" + riderId + EXTENSION;
    }

    /** Reads a key back; empty if it is not a delivery photo key we created. */
    public static Optional<PhotoKey> parse(String key) {
        if (key == null) {
            return Optional.empty();
        }
        String[] parts = key.split("/");
        if (parts.length != 3 || !FOLDER.equals(parts[0]) || !parts[2].endsWith(EXTENSION)) {
            return Optional.empty();
        }
        String orderId = parts[1];
        String riderId = parts[2].substring(0, parts[2].length() - EXTENSION.length());
        if (!Validation.isUuid(orderId) || !Validation.isUuid(riderId)) {
            return Optional.empty();
        }
        return Optional.of(new PhotoKey(orderId, riderId));
    }
}
