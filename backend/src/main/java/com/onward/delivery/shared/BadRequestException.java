package com.onward.delivery.shared;

/** The caller sent something we cannot accept. Becomes a 400 response with this message. */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
