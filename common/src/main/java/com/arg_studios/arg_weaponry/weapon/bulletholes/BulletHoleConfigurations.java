package com.arg_studios.arg_weaponry.weapon.bulletholes;

import com.arg_studios.arg_weaponry.item.WeaponRegistration;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import net.minecraft.resources.Identifier;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Resolves the complete Bullet Holes configuration of a weapon.
 *
 * <p>The server has the {@link WeaponDefinition} of the shot in hand and resolves directly. The client receives only the
 * weapon item id, so it looks the definition up in the shared registration list the loaders already populate. Both paths
 * end in {@link BulletHoleConfiguration#resolve(BulletHoleOverrides)}, so client and server cannot disagree about a
 * weapon that declares no configuration - it gets the Java defaults in both places.</p>
 */
public final class BulletHoleConfigurations {

    private static volatile Map<Identifier, BulletHoleConfiguration> cachedByItem = Map.of();
    private static volatile int cachedRegistrationSize = -1;

    private BulletHoleConfigurations() {
    }

    /**
     * @param definition the weapon definition, may be {@code null}
     * @return the complete configuration; the Java defaults when the weapon declares none
     */
    public static BulletHoleConfiguration of(WeaponDefinition definition) {
        if (definition == null) {
            return BulletHoleConfiguration.defaults();
        }
        return BulletHoleConfiguration.resolve(definition.bulletHoles());
    }

    /**
     * Resolves the configuration from a weapon item id.
     *
     * <p>The lookup is rebuilt only when the number of registered weapons changes. An unknown id (for example a weapon
     * that failed registration) still gets the Java defaults rather than no bullet holes at all.</p>
     *
     * @param itemId the weapon item id, may be {@code null}
     * @return the complete configuration, never {@code null}
     */
    public static BulletHoleConfiguration forItem(Identifier itemId) {
        if (itemId == null) {
            return BulletHoleConfiguration.defaults();
        }
        BulletHoleConfiguration configuration = byItem().get(itemId);
        return configuration == null ? BulletHoleConfiguration.defaults() : configuration;
    }

    /** Drops the resolved cache; used when the registration list changes or a world is reloaded. */
    public static void clearCache() {
        cachedByItem = Map.of();
        cachedRegistrationSize = -1;
    }

    private static Map<Identifier, BulletHoleConfiguration> byItem() {
        int size = WeaponRegistration.registeredWeaponIds().size();
        Map<Identifier, BulletHoleConfiguration> current = cachedByItem;
        if (cachedRegistrationSize == size) {
            return current;
        }
        Map<Identifier, BulletHoleConfiguration> rebuilt = new LinkedHashMap<>();
        for (WeaponRegistration.RegisteredWeapon weapon : WeaponRegistration.registeredWeapons()) {
            rebuilt.put(weapon.itemId(), of(weapon.plan().definition()));
        }
        Map<Identifier, BulletHoleConfiguration> immutable = Map.copyOf(rebuilt);
        cachedByItem = immutable;
        cachedRegistrationSize = size;
        return immutable;
    }
}
