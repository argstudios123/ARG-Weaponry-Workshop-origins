package com.arg_studios.arg_weaponry.weapon.bulletholes;

import com.arg_studios.arg_weaponry.json.JsonValues;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * Small, dependency-free JSON readers shared by the Bullet Holes override records.
 *
 * <p>Every reader is lenient in the same way the rest of the content-pack pipeline is: an absent or {@code null} value
 * means "not configured" and yields {@code null}, so the Java default applies; a wrongly typed or out-of-range value is
 * reported through the warning sink and also yields {@code null}. A single bad bullet-hole property can therefore never
 * reject a weapon or wipe out the other, valid overrides.</p>
 */
final class BulletHoleJson {

    private BulletHoleJson() {
    }

    static JsonObject object(JsonObject root, String key, String scope, BiConsumer<String, String> warning) {
        JsonElement element = root == null ? null : root.get(key);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonObject()) {
            warning.accept(scope + "." + key, "Expected an object but found " + JsonValues.describeType(element)
                    + "; the default is used");
            return null;
        }
        return element.getAsJsonObject();
    }

    static Boolean readBoolean(JsonObject root, String key, String scope, BiConsumer<String, String> warning) {
        JsonElement element = root == null ? null : root.get(key);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!JsonValues.isBoolean(element)) {
            warning.accept(scope + "." + key, "Expected true or false but found " + JsonValues.describeType(element)
                    + "; the default is used");
            return null;
        }
        return element.getAsBoolean();
    }

    static String readString(JsonObject root, String key, String scope, BiConsumer<String, String> warning) {
        JsonElement element = root == null ? null : root.get(key);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!JsonValues.isString(element)) {
            warning.accept(scope + "." + key, "Expected a string but found " + JsonValues.describeType(element)
                    + "; the default is used");
            return null;
        }
        String value = element.getAsString().trim();
        if (value.isEmpty()) {
            warning.accept(scope + "." + key, "The value is empty; the default is used");
            return null;
        }
        return value;
    }

    static Float readFloat(JsonObject root, String key, String scope, BiConsumer<String, String> warning) {
        Double value = readDouble(root, key, scope, warning);
        return value == null ? null : value.floatValue();
    }

    static Double readDouble(JsonObject root, String key, String scope, BiConsumer<String, String> warning) {
        JsonElement element = root == null ? null : root.get(key);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        Double value = JsonValues.asDouble(element);
        if (value == null || !Double.isFinite(value)) {
            warning.accept(scope + "." + key, "Expected a finite number but found " + JsonValues.describeType(element)
                    + "; the default is used");
            return null;
        }
        return value;
    }

    static Integer readInt(JsonObject root, String key, String scope, BiConsumer<String, String> warning) {
        JsonElement element = root == null ? null : root.get(key);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        Integer value = JsonValues.asInt(element);
        if (value == null) {
            warning.accept(scope + "." + key, "Expected a whole number but found " + JsonValues.describeType(element)
                    + "; the default is used");
            return null;
        }
        return value;
    }

    static void warnUnknownKeys(JsonObject object, Set<String> known, String scope,
                                BiConsumer<String, String> warning) {
        if (object == null) {
            return;
        }
        for (String key : object.keySet()) {
            if (!known.contains(key)) {
                warning.accept(scope + "." + key, "Unknown property; it is ignored");
            }
        }
    }

    /**
     * Reads an unbounded map of identifier to identifier.
     *
     * <p>There is no fixed list of supported keys: every well-formed entry is accepted, so a pack can map as many
     * blocks and tags as it needs. Entries are kept in file order, which is the order tag resolution uses.</p>
     */
    static Map<String, String> readIdentifierMap(JsonObject root, String key, String scope,
                                                 BiConsumer<String, String> warning) {
        JsonElement element = root == null ? null : root.get(key);
        if (element == null || element.isJsonNull()) {
            return Map.of();
        }
        if (!element.isJsonObject()) {
            warning.accept(scope + "." + key, "Expected an object of identifier mappings but found "
                    + JsonValues.describeType(element) + "; the defaults are used");
            return Map.of();
        }
        Map<String, String> result = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
            String mapped = entry.getKey();
            JsonElement valueElement = entry.getValue();
            if (!BulletHoleDefaults.isValidIdentifier(mapped)) {
                warning.accept(scope + "." + key, "Ignoring the mapping '" + mapped
                        + "' because it is not a 'namespace:path' identifier");
                continue;
            }
            if (!JsonValues.isString(valueElement)) {
                warning.accept(scope + "." + key, "Ignoring the mapping '" + mapped + "' because its value is "
                        + JsonValues.describeType(valueElement) + " instead of an identifier");
                continue;
            }
            String value = valueElement.getAsString().trim();
            if (!BulletHoleDefaults.isValidIdentifier(value)) {
                warning.accept(scope + "." + key, "Ignoring the mapping '" + mapped + "' because '" + value
                        + "' is not a 'namespace:path' identifier");
                continue;
            }
            result.put(mapped, value);
        }
        return result;
    }
}
