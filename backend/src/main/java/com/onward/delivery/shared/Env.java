package com.onward.delivery.shared;

/** Reads settings that the template passes to each function as environment variables. */
public final class Env {

    private Env() {
    }

    /** Fails at start-up, not halfway through a request, if the template forgot a setting. */
    public static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing environment variable " + name);
        }
        return value;
    }
}
