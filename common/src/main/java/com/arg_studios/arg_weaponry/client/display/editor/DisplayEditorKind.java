package com.arg_studios.arg_weaponry.client.display.editor;

/**
 * Which kind of ARG item the display editor is editing.
 */
public enum DisplayEditorKind {

    /** A registered ARG weapon. */
    WEAPON("Weapon"),

    /** A registered ARG attachment. */
    ATTACHMENT("Attachment"),

    /** A registered ARG ammunition item. */
    AMMO("Ammo");

    private final String label;

    DisplayEditorKind(String label) {
        this.label = label;
    }

    /** @return the header label shown in the editor. */
    public String label() {
        return label;
    }
}
