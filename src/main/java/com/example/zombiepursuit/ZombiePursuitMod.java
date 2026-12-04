package com.example.zombiepursuit;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

/**
 * Zombies Are Runners — NeoForge 1.21.1 port.
 *
 * <p>Original mod id stays {@code zombies_are_runners}; all assets keep the {@code zombie_pursuit}
 * namespace so sounds, particles, textures and lang keys stay byte-identical to the 1.20.1 release.</p>
 */
@Mod(ZombiePursuitMod.MOD_ID)
public final class ZombiePursuitMod {
    public static final String MOD_ID = "zombies_are_runners";
    public static final String ASSETS_ID = "zombie_pursuit";
    public static final org.slf4j.Logger LOG = com.mojang.logging.LogUtils.getLogger();

    public ZombiePursuitMod(IEventBus modBus, ModContainer container) {
        StructureProbe.bootstrap();
        ZombiePursuitData.register(modBus);
        ZombiePursuitSounds.register(modBus);
        ZombiePursuitItems.register(modBus);
        ZombiePursuitParticles.register(modBus);

        modBus.addListener(ZombiePursuitItems::onBuildTabContents);
        modBus.addListener(ZombiePursuitNetwork::register);

        container.registerConfig(ModConfig.Type.COMMON, ZombiePursuitConfig.SPEC, "zombies_are_runners-common.toml");
    }
}
