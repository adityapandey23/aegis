package com.example.alert_service.adapter.in.messaging.mapper;

import com.example.alert_service.domain.exception.InvalidAlertPayloadException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import tools.jackson.databind.JsonNode;

/** Small null-tolerant helpers shared by source mappers. */
final class JsonFields {
    /** Anything at or above this is treated as epoch millis rather than seconds (year ~5138 in seconds). */
    private static final long EPOCH_MILLIS_THRESHOLD = 100_000_000_000L;

    private JsonFields() {}

    /** Text value of a scalar field, or null when missing, null or blank. */
    static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || !value.isValueNode()) {
            return null;
        }
        String text = value.asString();
        return text.isBlank() ? null : text;
    }

    static String requiredText(JsonNode node, String field) {
        String value = text(node, field);
        if (value == null) {
            throw new InvalidAlertPayloadException("Missing required field '" + field + "'");
        }
        return value;
    }

    /** Accepts an ISO-8601 string, or epoch seconds/millis as a number or numeric string. */
    static Instant instant(JsonNode node, String field) {
        String value = text(node, field);
        if (value == null) {
            return null;
        }
        if (value.chars().allMatch(Character::isDigit)) {
            long epoch = Long.parseLong(value);
            return epoch >= EPOCH_MILLIS_THRESHOLD ? Instant.ofEpochMilli(epoch) : Instant.ofEpochSecond(epoch);
        }
        return Instant.parse(value);
    }

    static Instant requiredInstant(JsonNode node, String field) {
        Instant value = instant(node, field);
        if (value == null) {
            throw new InvalidAlertPayloadException("Missing required field '" + field + "'");
        }
        return value;
    }

    /** Flattens a JSON object of scalars into a string map; non-objects yield an empty map. */
    static Map<String, String> stringMap(JsonNode node) {
        Map<String, String> result = new LinkedHashMap<>();
        if (node == null || !node.isObject()) {
            return result;
        }
        for (Map.Entry<String, JsonNode> entry : node.properties()) {
            if (entry.getValue().isValueNode() && !entry.getValue().isNull()) {
                result.put(entry.getKey(), entry.getValue().asString());
            }
        }
        return result;
    }

    static String firstPresent(Map<String, String> map, String... keys) {
        for (String key : keys) {
            String value = map.get(key);
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }
}
