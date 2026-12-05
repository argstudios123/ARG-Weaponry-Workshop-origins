package com.arg_studios.arg_weaponry.fabric;

import com.arg_studios.arg_weaponry.ArgWeaponry;
import com.arg_studios.arg_weaponry.fabric.network.FabricWeaponNetworking;
import net.fabricmc.api.ModInitializer;


public class ArgWeaponryFabric implements ModInitializer {

    @Override
    public void onInitialize() {
        ArgWeaponry.init();
        ArgWeaponry.registerComponents();
        ArgWeaponry.registerItems();
        // The particle types named by the effect documents are registered in the same Fabric initialisation pass, while the
        // built-in registries are still open.
        ArgWeaponry.registerParticleTypes();
        ArgWeaponry.registerTabs();
        FabricCreativeTabContents.register();
        FabricWeaponNetworking.registerCommon();
    }
}
