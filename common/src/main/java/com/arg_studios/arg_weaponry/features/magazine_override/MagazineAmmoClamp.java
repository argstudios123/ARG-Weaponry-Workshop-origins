package com.arg_studios.arg_weaponry.features.magazine_override;

/**
 * The pure rule that keeps a magazine inside the capacity of the magazine actually fitted.
 *
 * <p>{@code magazine_override} makes the capacity a property of the stack, not of the definition, so a magazine swap can
 * make the stored count impossible: a gun loaded to 25 rounds whose extended magazine is removed now has a 20-round
 * magazine. This class decides how that count is split; handing the excess back to the player is
 * {@link MagazineAmmoReturn}'s job, and it is the only place that needs a game.</p>
 *
 * <p>A magazine that could have been filled by the Creative ammunition fallback discards its excess instead of returning
 * it, because those rounds never came from an inventory; see {@link #resolve(int, Integer, boolean)}.</p>
 *
 * <p>Deliberately free of Minecraft types - like {@code AmmunitionPolicy} - so the split can be asserted without a
 * running game.</p>
 */
public final class MagazineAmmoClamp {

    /**
     * How a loaded count is split by a capacity.
     *
     * @param kept     the rounds that stay in the magazine
     * @param returned the rounds that have to leave the magazine
     */
    public record Clamp(int kept, int returned) {

        public Clamp {
            kept = Math.max(0, kept);
            returned = Math.max(0, returned);
        }

        /** @return whether any round has to leave the magazine. */
        public boolean overflows() {
            return returned > 0;
        }
    }

    /**
     * The full decision for one over-filled magazine.
     *
     * <p>{@code returnedAsItems} is {@code false} when the rounds came from the Creative ammunition fallback: those were
     * never taken from an inventory, so handing them back as real items would mint ammunition out of nothing. They are
     * discarded instead.</p>
     *
     * @param kept            the rounds that stay in the magazine
     * @param returned        the rounds that leave it
     * @param returnedAsItems whether those rounds are handed back as real ammunition items ({@code false} = discard)
     */
    public record Resolution(int kept, int returned, boolean returnedAsItems) {

        public Resolution {
            kept = Math.max(0, kept);
            returned = Math.max(0, returned);
        }

        /** @return whether any round has to leave the magazine. */
        public boolean overflows() {
            return returned > 0;
        }
    }

    private MagazineAmmoClamp() {
    }

    /**
     * The pure clamp rule.
     *
     * <p>A {@code null}, zero or negative bound means "no finite magazine" (an unlimited weapon, or a definition that
     * declares no capacity at all): nothing is clamped, because there is no smaller magazine to honour.</p>
     *
     * @param loaded        the rounds currently in the magazine
     * @param capacityBound the effective capacity in rounds, or {@code null} when the weapon has no finite magazine
     * @return the split of {@code loaded}; {@code kept + returned == loaded}
     */
    public static Clamp clamp(int loaded, Integer capacityBound) {
        int stored = Math.max(0, loaded);
        if (capacityBound == null || capacityBound <= 0 || stored <= capacityBound) {
            return new Clamp(stored, 0);
        }
        return new Clamp(capacityBound, stored - capacityBound);
    }

    /**
     * The full decision for one over-filled magazine, including where the rounds came from.
     *
     * <p>The game stores a magazine as a plain round count, so the origin of a round cannot be read back from the stack.
     * It is decided by the same rule that let the reload use the Creative fallback: a Creative player holding a weapon
     * that declares {@code creative_ammo} may have filled the magazine without spending an item, so the excess of such a
     * magazine is discarded instead of handed back. Every other magazine returns its excess as real ammunition.</p>
     *
     * @param loaded        the rounds currently in the magazine
     * @param capacityBound the effective capacity in rounds, or {@code null} when the weapon has no finite magazine
     * @param creativeSupply whether the magazine could have been filled by the Creative ammunition fallback
     * @return the decision; {@code kept + returned == loaded}
     */
    public static Resolution resolve(int loaded, Integer capacityBound, boolean creativeSupply) {
        Clamp clamp = clamp(loaded, capacityBound);
        return new Resolution(clamp.kept(), clamp.returned(), !creativeSupply);
    }
}
