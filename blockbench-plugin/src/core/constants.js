/*
 * ARG Weaponry Workshop Origins - Blockbench companion plugin
 * Shared identity and compatibility constants.
 *
 * These values mirror the Minecraft mod source. They are not guesses:
 * - the mod id comes from gradle.properties;
 * - the pack root and subdirectories come from ContentPackScanner / the loaders;
 * - the bone names come from ModelBoneNames;
 * - the display contexts come from WeaponDisplayLoader.KNOWN_CONTEXTS.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    ARGWO.VERSION = '0.8.0';
    ARGWO.PLUGIN_ID = 'arg_weaponry_workshop_origins';
    ARGWO.PLUGIN_TITLE = 'ARG Weaponry Workshop Origins';
    ARGWO.MENU_ID = 'arg_weaponry_workshop_origins';
    ARGWO.PANEL_ID = 'arg_weaponry_workshop_origins_panel';
    ARGWO.DISPLAY_PANEL_ID = 'arg_weaponry_workshop_origins_display_panel';
    ARGWO.ADS_PANEL_ID = 'arg_weaponry_workshop_origins_ads_panel';
    ARGWO.ADS_MODE_ID = 'arg_ads';
    ARGWO.ADS_TOOL_ID = 'arg_weaponry_ads_preview_tool';
    ARGWO.ARG_FORMAT_ID = 'arg_animated_model';
    ARGWO.STYLE_ID = 'arg_weaponry_workshop_origins_styles';
    /* ARG ADS reticle. A data URL is accepted by Blockbench.getIconNode for formats and modes. */
    ARGWO.ADS_ICON = 'data:image/svg+xml;base64,PHN2ZyB4bWxucz0iaHR0cDovL3d3dy53My5vcmcvMjAwMC9zdmciIHdpZHRoPSI2NCIgaGVpZ2h0PSI2NCIgdmlld0JveD0iMCAwIDY0IDY0Ij4KPHJlY3Qgd2lkdGg9IjY0IiBoZWlnaHQ9IjY0IiByeD0iMTQiIGZpbGw9IiMxNDE4MWYiLz4KPGNpcmNsZSBjeD0iMzIiIGN5PSIzMiIgcj0iMTciIGZpbGw9Im5vbmUiIHN0cm9rZT0iI2RlOTQ0MCIgc3Ryb2tlLXdpZHRoPSI0Ii8+CjxwYXRoIGQ9Ik0zMiA4djExTTMyIDQ1djExTTggMzJoMTFNNDUgMzJoMTEiIHN0cm9rZT0iI2RlOTQ0MCIgc3Ryb2tlLXdpZHRoPSI0IiBzdHJva2UtbGluZWNhcD0icm91bmQiLz4KPGNpcmNsZSBjeD0iMzIiIGN5PSIzMiIgcj0iNC41IiBmaWxsPSIjOWRmMGI0Ii8+CjxwYXRoIGQ9Ik0yMCAyMGwtNS01TTQ0IDIwbDUtNSIgc3Ryb2tlPSIjOWRmMGI0IiBzdHJva2Utd2lkdGg9IjMiIHN0cm9rZS1saW5lY2FwPSJyb3VuZCIvPgo8L3N2Zz4=';

    ARGWO.MOD = Object.freeze({
        id: 'arg_weaponry',
        name: 'ARG Weaponry Workshop Origins',
        minecraftVersion: '26.3',
        packRoot: 'assets/arg_weaponry/weapon_packs',
        defaultPack: 'arg_default_pack',
        defaultNamespace: 'arg_pack'
    });

    ARGWO.PATHS = Object.freeze({
        /** A pack contains assets/<namespace>/... directly below its directory. */
        assetsPrefix: 'assets',
        weaponRegistry: 'weapons_registry/weapons',
        display: 'display',
        models: 'models',
        animations: 'animations',
        textures: 'textures',
        defaultAnimations: 'default_animations'
    });

    ARGWO.SUFFIXES = Object.freeze({
        json: ['.json'],
        animation: ['.json', '.animation.json'],
        texture: ['.png']
    });

    ARGWO.BONES = Object.freeze({
        base: 'base',
        adsOffset: 'ads_offset',
        camera: 'camera',
        defaultView: 'default_view',
        aimingView: 'aiming_view'
    });

    ARGWO.RESEARCH_LINKS = Object.freeze({
        displayLoader: 'common/src/main/java/com/arg_studios/arg_weaponry/client/display/WeaponDisplayLoader.java',
        displayTransform: 'common/src/main/java/com/arg_studios/arg_weaponry/client/display/DisplayTransform.java',
        displayTransformMatrix: 'common/src/main/java/com/arg_studios/arg_weaponry/client/display/DisplayTransformMatrix.java',
        geometryParser: 'common/src/main/java/com/arg_studios/arg_weaponry/weapon/model/BedrockGeometryParser.java',
        polyMeshGeometry: 'common/src/main/java/com/arg_studios/arg_weaponry/weapon/model/PolyMeshGeometry.java',
        weaponRenderer: 'common/src/main/java/com/arg_studios/arg_weaponry/client/render/WeaponRenderer.java',
        adsConstraint: 'common/src/main/java/com/arg_studios/arg_weaponry/weapon/aiming/AdsConstraint.java',
        weaponAiming: 'common/src/main/java/com/arg_studios/arg_weaponry/client/aiming/WeaponAiming.java',
        viewController: 'common/src/main/java/com/arg_studios/arg_weaponry/client/animation/WeaponViewController.java',
        firstPersonPass: 'common/src/main/java/com/arg_studios/arg_weaponry/client/render/FirstPersonWeaponPass.java'
    });

    /** The Bedrock display-context keys the mod accepts, in the loader's order. */
    ARGWO.DISPLAY_CONTEXT_IDS = Object.freeze([
        'none',
        'thirdperson_lefthand',
        'thirdperson_righthand',
        'firstperson_lefthand',
        'firstperson_righthand',
        'head',
        'gui',
        'ground',
        'fixed',
        'on_shelf'
    ]);
})(typeof globalThis !== 'undefined' ? globalThis : this);
