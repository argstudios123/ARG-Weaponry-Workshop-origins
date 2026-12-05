package com.arg_studios.arg_weaponry.weapon.bullettrails;

import com.arg_studios.arg_weaponry.item.WeaponRegistration;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import net.minecraft.resources.Identifier;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Resolves the bullet-trail configuration of a weapon.
 *
 * <p>The server has the {@link WeaponDefinition} of the shot in hand and resolves directly. The client receives only the
 * weapon item id, so it looks the definition up in the registration list the loaders already populate. Both paths end in
 * the same {@link BulletTrailConfig}, so a weapon that declares nothing gets the Java defaults on both sides; the trail
 * packet itself therefore carries no configuration at all.</p>
 */
public final class BulletTrailConfigs {

    private static volatile Map<Identifier, BulletTrailConfig> cachedByItem = Map.of();
    private static volatile int cachedRegistrationSize = -1;

    private BulletTrailConfigs() {
    }

    /**
     * @param definition the weapon definition, may be {@code null}
     * @return the weapon's configuration, or the Java defaults when it declares none
     */
    public static BulletTrailConfig of(WeaponDefinition definition) {
        if (definition == null) {
            return BulletTrailConfig.defaults();
        }
        BulletTrailConfig declared = definition.bulletTrails();
        return declared == null ? BulletTrailConfig.defaults() : declared;
    }

    /**
     * Resolves the configuration from a weapon item id.
     *
     * <p>The lookup is rebuilt only when the number of registered weapons changes, so it costs nothing per shot. An
     * unknown id still gets the Java defaults rather than no trail at all.</p>
     *
     * @param itemId the weapon item id, may be {@code null}
     * @return the configuration, never {@code null}
     */
    public static BulletTrailConfig forItem(Identifier itemId) {
        if (itemId == null) {
            return BulletTrailConfig.defaults();
        }
        BulletTrailConfig configuration = byItem().get(itemId);
        return configuration == null ? BulletTrailConfig.defaults() : configuration;
    }

    /** Drops the resolved cache; used when the registration list changes or a world is reloaded. */
    public static void clearCache() {
        cachedByItem = Map.of();
        cachedRegistrationSize = -1;
    }

    private static Map<Identifier, BulletTrailConfig> byItem() {
        int size = WeaponRegistration.registeredWeaponIds().size();
        Map<Identifier, BulletTrailConfig> current = cachedByItem;
        if (cachedRegistrationSize == size) {
            return current;
        }
        Map<Identifier, BulletTrailConfig> rebuilt = new LinkedHashMap<>();
        for (WeaponRegistration.RegisteredWeapon weapon : WeaponRegistration.registeredWeapons()) {
            rebuilt.put(weapon.itemId(), of(weapon.plan().definition()));
        }
        Map<Identifier, BulletTrailConfig> immutable = Map.copyOf(rebuilt);
        cachedByItem = immutable;
        cachedRegistrationSize = size;
        return immutable;
    }
}
