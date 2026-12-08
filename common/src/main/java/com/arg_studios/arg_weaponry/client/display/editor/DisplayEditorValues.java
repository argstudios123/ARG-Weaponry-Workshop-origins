package com.arg_studios.arg_weaponry.client.display.editor;

import com.arg_studios.arg_weaponry.client.display.DisplayTransform;
import com.arg_studios.arg_weaponry.client.display.WeaponDisplay;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The values the in-game display editor edits, and the {@code display_views} document it exports.
 *
 * <p>Nine numbers per context: translation X/Y/Z (1/16 block), rotation X/Y/Z (degrees) and scale X/Y/Z. The class is free of
 * Minecraft types, so omitted-property handling and the exported schema are unit tested without a client.</p>
 *
 * <h2>Omitted properties</h2>
 * <p>The schema treats a missing property as its neutral value (translation {@code [0,0,0]}, rotation {@code [0,0,0]}, scale
 * {@code [1,1,1]}). Export therefore writes a property only when it is not neutral, and a context only when at least one of its
 * properties is. Nothing is invented, and an untouched context disappears from the document exactly like the shipped example.
 * </p>
 */
public final class DisplayEditorValues {

    /**
     * Contexts a weapon may edit and export: world and third-person only.
     *
     * <p>Weapons never author first-person or GUI keys. Those stay on attachments and ammo.</p>
     */
    public static final List<String> WEAPON_CONTEXTS = List.of(
            "thirdperson_righthand",
            "thirdperson_lefthand",
            "ground",
            "fixed",
            "head",
            "on_shelf");

    /**
     * Contexts an attachment or ammo item may edit and export, including first-person and GUI.
     */
    public static final List<String> ITEM_CONTEXTS = List.of(
            "firstperson_righthand",
            "firstperson_lefthand",
            "thirdperson_righthand",
            "thirdperson_lefthand",
            "gui",
            "ground",
            "fixed",
            "head",
            "on_shelf");

    /**
     * The full chip set (attachments and ammo). Weapon chips are {@link #WEAPON_CONTEXTS}.
     */
    public static final List<String> CONTEXTS = ITEM_CONTEXTS;

    /**
     * Contexts that are stored in the document but have no chip of their own.
     *
     * <p>Empty: every context the files support is editable. Kept as a named list so older tests and
     * import/export code that walked it still compile.</p>
     */
    public static final List<String> STORED_CONTEXTS = List.of();

    /** Every context stored in the in-memory editor, in a stable order. */
    public static final List<String> ALL_CONTEXTS = ITEM_CONTEXTS;

    /**
     * @param kind the held item kind, may be {@code null}
     * @return the contexts that kind may edit and export
     */
    public static List<String> contextsFor(DisplayEditorKind kind) {
        return kind == null ? ITEM_CONTEXTS : kind.contexts();
    }

    /** Number of editable numbers per context: three vectors of three. */
    public static final int FIELD_COUNT = 9;

    /** Field indices: translation starts at 0, rotation at 3, scale at 6. */
    public static final int TRANSLATION = 0;
    public static final int ROTATION = 3;
    public static final int SCALE = 6;

    /**
     * @param context a serialized context name
     * @return the short chip label the editor shows
     */
    public static String chipLabel(String context) {
        if (context == null) {
            return "";
        }
        return switch (context) {
            case "firstperson_righthand" -> "1st Right";
            case "firstperson_lefthand" -> "1st Left";
            case "thirdperson_righthand" -> "3rd Right";
            case "thirdperson_lefthand" -> "3rd Left";
            case "gui" -> "GUI";
            case "ground" -> "Ground";
            case "fixed" -> "Fixed";
            case "head" -> "Head";
            case "on_shelf" -> "Shelf";
            default -> context;
        };
    }

    /**
     * @param context a serialized context name
     * @return the section heading for that family of contexts
     */
    public static String groupHeading(String context) {
        if (context == null) {
            return "";
        }
        if (context.startsWith("firstperson")) {
            return "First person";
        }
        if (context.startsWith("thirdperson")) {
            return "Third person";
        }
        return "World";
    }

    private final Map<String, float[]> values = new LinkedHashMap<>();

    public DisplayEditorValues() {
        for (String context : ALL_CONTEXTS) {
            values.put(context, neutral());
        }
    }

    /** @return a neutral vector set: no translation, no rotation, unit scale. */
    public static float[] neutral() {
        return new float[] {0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F};
    }

    /**
     * @param context a context name; unknown names get a neutral vector
     * @return the nine values for that context
     */
    public float[] get(String context) {
        return values.getOrDefault(context, neutral());
    }

    /**
     * @param context a context name
     * @param field   a field index {@code 0..8}
     * @return the current value
     */
    public float get(String context, int field) {
        return get(context)[Math.max(0, Math.min(FIELD_COUNT - 1, field))];
    }

    /**
     * @param context a context name
     * @param field   a field index {@code 0..8}
     * @param value   the new value
     */
    public void set(String context, int field, float value) {
        set(context, field, value, false);
    }

    /**
     * Writes one value, optionally propagating a scale change to the other two scale axes.
     *
     * <p>Translation and rotation are never synchronised: only the scale group is. With {@code syncScale} enabled a change to
     * any of S X/S Y/S Z writes the same value to all three, which is what a uniform item scale needs.</p>
     *
     * @param context   a context name
     * @param field     a field index {@code 0..8}
     * @param value     the new value
     * @param syncScale whether the three scale axes must stay equal
     */
    public void set(String context, int field, float value, boolean syncScale) {
        if (!values.containsKey(context) || field < 0 || field >= FIELD_COUNT || !Float.isFinite(value)) {
            return;
        }
        float[] target = values.get(context);
        if (syncScale && field >= SCALE) {
            target[SCALE] = value;
            target[SCALE + 1] = value;
            target[SCALE + 2] = value;
            return;
        }
        target[field] = value;
    }

    /** @param context the context to restore to its neutral values. */
    public void reset(String context) {
        if (values.containsKey(context)) {
            values.put(context, neutral());
        }
    }

    /** Restores every context to its neutral values. */
    public void resetAll() {
        for (String context : ALL_CONTEXTS) {
            values.put(context, neutral());
        }
    }

    /**
     * Copies a parsed display configuration into the editor. Omitted properties arrive as their neutral value, which the
     * document builder omits again on export.
     *
     * @param display the selected item's display, may be {@code null}
     */
    public void load(WeaponDisplay display) {
        loadTransforms(display == null ? null : display::transform);
    }

    /**
     * Copies per-context transforms into the editor from any display document the loaders already understand.
     *
     * @param lookup a context-name to transform lookup, may be {@code null}
     */
    public void loadTransforms(java.util.function.Function<String, DisplayTransform> lookup) {
        resetAll();
        if (lookup == null) {
            return;
        }
        for (String context : ALL_CONTEXTS) {
            DisplayTransform transform = lookup.apply(context);
            if (transform == null) {
                continue;
            }
            float[] target = values.get(context);
            target[0] = transform.translation().x();
            target[1] = transform.translation().y();
            target[2] = transform.translation().z();
            target[3] = transform.rotation().x();
            target[4] = transform.rotation().y();
            target[5] = transform.rotation().z();
            target[6] = transform.scale().x();
            target[7] = transform.scale().y();
            target[8] = transform.scale().z();
        }
    }

    /**
     * @param context a context name
     * @return the authored transform for that context, as edited
     */
    public DisplayTransform transform(String context) {
        float[] v = get(context);
        return new DisplayTransform(new Vec3(v[0], v[1], v[2]), new Vec3(v[3], v[4], v[5]),
                new Vec3(v[6], v[7], v[8]));
    }

    /**
     * Builds the exported {@code display_views} document for every stored context.
     *
     * @return the document, with only non-neutral properties and only contexts that declare at least one
     */
    public JsonObject document() {
        return document(ALL_CONTEXTS);
    }

    /**
     * Builds the exported {@code display_views} document for one item kind.
     *
     * <p>A weapon export never writes {@code firstperson_*} or {@code gui}, even when those values are
     * sitting in memory from an imported file.</p>
     *
     * @param kind the item kind, may be {@code null} to export every stored context
     * @return the document
     */
    public JsonObject document(DisplayEditorKind kind) {
        return document(contextsFor(kind));
    }

    private JsonObject document(List<String> contexts) {
        JsonObject views = new JsonObject();
        if (contexts != null) {
            for (String context : contexts) {
                float[] v = values.get(context);
                if (v == null) {
                    continue;
                }
                JsonObject entry = new JsonObject();
                if (nonNeutral(v, TRANSLATION, 0.0F)) {
                    entry.add("translation", array(v, TRANSLATION));
                }
                if (nonNeutral(v, ROTATION, 0.0F)) {
                    entry.add("rotation", array(v, ROTATION));
                }
                if (nonNeutral(v, SCALE, 1.0F)) {
                    entry.add("scale", array(v, SCALE));
                }
                if (!entry.isEmpty()) {
                    views.add(context, entry);
                }
            }
        }
        JsonObject root = new JsonObject();
        root.add("display_views", views);
        return root;
    }

    /**
     * Replaces the editor values from a {@code display_views} document (or the legacy {@code display} spelling).
     *
     * @param text the JSON text, may be {@code null}
     * @return {@code true} when a document was read and applied
     */
    public boolean loadJson(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        try {
            JsonElement parsed = JsonParser.parseString(text);
            if (!parsed.isJsonObject()) {
                return false;
            }
            JsonObject root = parsed.getAsJsonObject();
            JsonElement views = root.has("display_views") ? root.get("display_views")
                    : root.has("display") ? root.get("display") : root;
            if (views == null || !views.isJsonObject()) {
                return false;
            }
            resetAll();
            for (String context : ALL_CONTEXTS) {
                JsonElement element = views.getAsJsonObject().get(context);
                if (element == null || !element.isJsonObject()) {
                    continue;
                }
                JsonObject entry = element.getAsJsonObject();
                read(entry, "translation", values.get(context), TRANSLATION, 0.0F);
                read(entry, "rotation", values.get(context), ROTATION, 0.0F);
                read(entry, "scale", values.get(context), SCALE, 1.0F);
            }
            return true;
        } catch (RuntimeException exception) {
            return false;
        }
    }

    private static void read(JsonObject entry, String key, float[] target, int offset, float neutral) {
        JsonElement element = entry.get(key);
        if (element == null || !element.isJsonArray()) {
            for (int axis = 0; axis < 3; axis++) {
                target[offset + axis] = neutral;
            }
            return;
        }
        JsonArray array = element.getAsJsonArray();
        for (int axis = 0; axis < 3; axis++) {
            try {
                JsonElement value = array.size() > axis ? array.get(axis) : null;
                target[offset + axis] = value == null ? neutral : value.getAsFloat();
            } catch (RuntimeException exception) {
                target[offset + axis] = neutral;
            }
        }
    }

    private static boolean nonNeutral(float[] values, int offset, float neutral) {
        return values[offset] != neutral || values[offset + 1] != neutral || values[offset + 2] != neutral;
    }

    /**
     * Writes one vector. Integral values are written as integers, so an export reads {@code [0, -2.25, -4.25]} rather than
     * {@code [0.0, -2.25, -4.25]} and matches the authored documents exactly.
     */
    private static JsonArray array(float[] values, int offset) {
        JsonArray array = new JsonArray();
        for (int axis = 0; axis < 3; axis++) {
            float value = values[offset + axis];
            if (value == Math.rint(value) && Math.abs(value) < 1.0E7F) {
                array.add((int) value);
            } else {
                array.add(value);
            }
        }
        return array;
    }
}
