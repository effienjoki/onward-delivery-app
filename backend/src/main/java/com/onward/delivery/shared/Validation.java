package com.onward.delivery.shared;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.UUID;
import java.util.regex.Pattern;

/** Checks what customers type before it is saved. */
public final class Validation {

    /**
     * Letters (any language), numbers, spaces and common address punctuation.
     * Quotes, backslashes and line breaks are refused because this text is
     * placed into JSON events by the pipes and into emails; refusing them at
     * the door means no later step can be broken by it.
     */
    private static final Pattern SAFE_TEXT = Pattern.compile("^[\\p{L}\\p{N} .,'#/()&:+\\-]+$");

    public static final String ALLOWED_CHARACTERS = "letters, numbers, spaces and . , ' # / ( ) & : + -";

    private Validation() {
    }

    /** Returns the trimmed text of a required field, or throws BadRequestException. */
    public static String text(JsonNode body, String field, int maxLength) {
        JsonNode node = body.get(field);
        if (node == null || !node.isTextual()) {
            throw new BadRequestException(field + " is required");
        }
        String value = node.asText().strip().replaceAll("\\s+", " ");
        if (value.isEmpty()) {
            throw new BadRequestException(field + " is required");
        }
        if (value.length() > maxLength) {
            throw new BadRequestException(field + " must be at most " + maxLength + " characters");
        }
        if (!SAFE_TEXT.matcher(value).matches()) {
            throw new BadRequestException(field + " may only contain " + ALLOWED_CHARACTERS);
        }
        return value;
    }

    /** True for a standard UUID such as 3f2b1c9e-8d4a-4f6e-9b7a-1c2d3e4f5a6b. */
    public static boolean isUuid(String value) {
        if (value == null || value.length() != 36) {
            return false;
        }
        try {
            UUID.fromString(value);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
