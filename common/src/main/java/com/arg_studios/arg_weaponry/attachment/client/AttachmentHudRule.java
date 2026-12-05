package com.arg_studios.arg_weaponry.attachment.client;

/**
 * When the gameplay overlay must be suppressed, as a pure rule.
 *
 * <p>Kept apart from the mixin so the decision can be asserted headlessly: the HUD hides only while the attachment screen is the
 * current screen <em>and</em> there is a world to come back to. Anything else - no world yet, a different screen, the screen
 * closing - leaves the overlay exactly as the player configured it, which is why no setting is ever written.</p>
 */
public final class AttachmentHudRule {

    private AttachmentHudRule() {
    }

    /**
     * @param attachmentScreenOpen whether the attachment screen is the current screen
     * @param inWorld              whether a client world is loaded
     * @return whether the overlay must be skipped this frame
     */
    public static boolean shouldHide(boolean attachmentScreenOpen, boolean inWorld) {
        return attachmentScreenOpen && inWorld;
    }
}
