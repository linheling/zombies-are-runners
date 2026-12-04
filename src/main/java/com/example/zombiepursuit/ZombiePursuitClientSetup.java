package com.example.zombiepursuit;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * Wires the client-only sinks the network handlers call into.
 *
 * <p>1.20.1 dispatched these straight from the packet handler through {@code DistExecutor}. NeoForge 1.21.1
 * dropped {@code DistExecutor}, and touching client classes from a handler class that also loads on a dedicated
 * server is a footgun — so the payload handlers push into {@link ZombiePursuitNetwork.ClientHooks}, and the
 * client installs the real implementations here.</p>
 */
@EventBusSubscriber(modid = ZombiePursuitMod.MOD_ID, value = {Dist.CLIENT}, bus = EventBusSubscriber.Bus.MOD)
public final class ZombiePursuitClientSetup {
    private ZombiePursuitClientSetup() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        ZombiePursuitNetwork.ClientHooks.sandSplash = SandSplashOverlay::trigger;
        ZombiePursuitNetwork.ClientHooks.hordeMusic = HordeMusicClient::setState;
        ZombiePursuitNetwork.ClientHooks.clownMusic = ClownMusicClient::setPlaying;
        ZombiePursuitNetwork.ClientHooks.beatenMusic = BeatenMusicClient::setPlaying;
    }
}
