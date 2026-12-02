package com.arg_studios.arg_weaponry.client.hud.editor;

import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The pure rules behind the global excluded-elements selector.
 *
 * <p>The editor keeps the UI state in the screen, but the supported list, the legacy-id preservation and the summary are
 * values that can be asserted without a game. Legacy ids already present in the document are appended as selectable rows, so
 * opening and applying the selector never silently drops an id this build no longer recognises.</p>
 */
final class WeaponHudExclusionModel {

    private static final List<Choice> SUPPORTED = List.of(
            new Choice("reloading_text", "Reloading Text"),
            new Choice("low_ammo_text_on_crosshair", "Low Ammo Text"),
            new Choice("ammo_counter", "Ammo Counter"),
            new Choice("reserve_ammo", "Reserve Ammo"),
            new Choice("fireModeText", "Fire Mode Text"));

    private WeaponHudExclusionModel() {
    }

    /** One selectable HUD id and its readable name. */
    record Choice(String id, String label) {
    }

    /**
     * @param config the open HUD document
     * @return the five supported ids in display order, followed by any legacy id already in the global rotation
     */
    static List<Choice> choices(WeaponHudConfig config) {
        List<Choice> choices = new ArrayList<>(SUPPORTED);
        Set<String> known = new LinkedHashSet<>();
        for (Choice choice : choices) {
            known.add(choice.id());
        }
        if (config != null && config.rotation() != null) {
            for (String id : config.rotation().excludeElements()) {
                if (id != null && known.add(id)) {
                    choices.add(new Choice(id, "Legacy / unknown"));
                }
            }
        }
        return choices;
    }

    /**
     * @param selected the current draft
     * @param id       the row clicked
     * @return a new draft with the id toggled; the input set is never mutated
     */
    static Set<String> toggle(Set<String> selected, String id) {
        Set<String> result = new LinkedHashSet<>(selected == null ? Set.of() : selected);
        if (id != null) {
            if (!result.remove(id)) {
                result.add(id);
            }
        }
        return result;
    }

    /**
     * @param selected the selected ids
     * @return {@code None} or a compact count such as {@code 3 selected}
     */
    static String summary(Set<String> selected) {
        int count = selected == null ? 0 : selected.size();
        return count == 0 ? "None" : count + " selected";
    }

    /** @return a mutable copy suitable for the selector draft */
    static Set<String> copy(Set<String> values) {
        return new LinkedHashSet<>(values == null ? Set.of() : values);
    }
}
