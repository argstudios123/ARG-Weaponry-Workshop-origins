package com.arg_studios.arg_weaponry.features.model_part_visibility;


public record GunLiveState(String fireMode, Boolean inHands, Boolean reloading, Boolean emptyReload, Boolean aiming) {

    /** The live state of a draw that knows none of these values: every live condition reports unknown and is skipped. */
    public static final GunLiveState UNKNOWN = new GunLiveState(null, null, null, null, null);

    public GunLiveState {
        fireMode = fireMode == null || fireMode.isBlank() ? null : fireMode.trim();
    }

    /** @return whether any live field is known, i.e. whether this state can answer anything at all. */
    public boolean isEmpty() {
        return fireMode == null && inHands == null && reloading == null && emptyReload == null && aiming == null;
    }
}
