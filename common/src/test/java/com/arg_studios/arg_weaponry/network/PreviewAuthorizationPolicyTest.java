package com.arg_studios.arg_weaponry.network;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Server-side authorization decisions for the previewer. */
class PreviewAuthorizationPolicyTest {

    @Test
    void singleplayerHostIsAlwaysAllowed() {
        PreviewAuthorizationPolicy.Decision decision =
                PreviewAuthorizationPolicy.decide(true, 0, PreviewAuthorizationPolicy.DEFAULT_REQUIRED_PERMISSION_LEVEL);

        assertTrue(decision.granted());
        assertEquals("singleplayer host", decision.reason());
    }

    @Test
    void aRegularMultiplayerPlayerIsDenied() {
        PreviewAuthorizationPolicy.Decision decision =
                PreviewAuthorizationPolicy.decide(false, 0, PreviewAuthorizationPolicy.DEFAULT_REQUIRED_PERMISSION_LEVEL);

        assertFalse(decision.granted());
        assertEquals(0, decision.permissionLevel());
        assertTrue(decision.reason().contains("level 2"));
    }

    @Test
    void aNonOperatorAdminOrModeratorLevelIsDenied() {
        assertFalse(PreviewAuthorizationPolicy.decide(false, 1,
                PreviewAuthorizationPolicy.DEFAULT_REQUIRED_PERMISSION_LEVEL).granted());
    }

    @Test
    void levelTwoAndHigherOperatorsAreAllowed() {
        assertTrue(PreviewAuthorizationPolicy.decide(false, 2,
                PreviewAuthorizationPolicy.DEFAULT_REQUIRED_PERMISSION_LEVEL).granted());
        assertTrue(PreviewAuthorizationPolicy.decide(false, 3,
                PreviewAuthorizationPolicy.DEFAULT_REQUIRED_PERMISSION_LEVEL).granted());
        assertTrue(PreviewAuthorizationPolicy.decide(false, 4,
                PreviewAuthorizationPolicy.DEFAULT_REQUIRED_PERMISSION_LEVEL).granted());
    }

    @Test
    void outOfRangeLevelsAreClampedSafely() {
        assertFalse(PreviewAuthorizationPolicy.decide(false, -50, 2).granted());
        assertTrue(PreviewAuthorizationPolicy.decide(false, 50, 2).granted());
        assertEquals(4, PreviewAuthorizationPolicy.decide(false, 50, 2).permissionLevel());
    }
}
