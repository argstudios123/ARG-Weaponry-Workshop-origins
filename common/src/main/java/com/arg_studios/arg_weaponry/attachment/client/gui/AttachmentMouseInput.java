package com.arg_studios.arg_weaponry.attachment.client.gui;

/**
 * Which mouse button the attachment screen reacts to.
 *
 * <p>Mouse buttons in this Minecraft version are <strong>one based</strong>: {@code InputConstants.MOUSE_BUTTON_LEFT} is
 * {@code 1}, middle is {@code 2} and right is {@code 3}, and {@code MouseButtonEvent#button()} returns exactly that value. A
 * guard written as {@code event.button() == 0} therefore matches nothing - the left button is {@code 1} - and a screen that used
 * it forwarded every click to the parent handler, which is why slot rows could not be selected at all.</p>
 *
 * <p>Pure on purpose: the constant is named here, documented against the vanilla one and asserted in a test, so the one-based
 * convention cannot silently regress into a dead click handler again.</p>
 */
public final class AttachmentMouseInput {

    /** The primary (left) button, matching {@code InputConstants.MOUSE_BUTTON_LEFT}. */
    public static final int PRIMARY_BUTTON = 1;

    /** The middle button, matching {@code InputConstants.MOUSE_BUTTON_MIDDLE}. */
    public static final int MIDDLE_BUTTON = 2;

    /** The secondary (right) button, matching {@code InputConstants.MOUSE_BUTTON_RIGHT}. */
    public static final int SECONDARY_BUTTON = 3;

    private AttachmentMouseInput() {
    }

    /**
     * @param button a {@code MouseButtonEvent#button()} value
     * @return whether it is the primary button, the only one this screen acts on
     */
    public static boolean isPrimary(int button) {
        return button == PRIMARY_BUTTON;
    }
}
