package com.onward.delivery.shared;

import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Small helpers for DynamoDB items. */
public final class Items {

    private Items() {
    }

    public static AttributeValue s(String value) {
        return AttributeValue.fromS(value);
    }

    public static AttributeValue n(long value) {
        return AttributeValue.fromN(Long.toString(value));
    }

    /** Copies the listed text fields of an item into a plain map for a JSON response. */
    public static Map<String, String> pick(Map<String, AttributeValue> item, List<String> fields) {
        Map<String, String> out = new LinkedHashMap<>();
        for (String field : fields) {
            AttributeValue value = item.get(field);
            if (value != null && value.s() != null) {
                out.put(field, value.s());
            }
        }
        return out;
    }
}
