package com.example.zombiepursuit;

import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

@EventBusSubscriber(
   modid = ZombiePursuitMod.MOD_ID,
   value = {Dist.CLIENT},
   bus = EventBusSubscriber.Bus.MOD
)
public final class ZombiePursuitClientEvents {
    private ZombiePursuitClientEvents() {
    }

    @SubscribeEvent
    public static void registerZombieRenderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(EntityType.ZOMBIE, ZombiePursuitRenderer::new);
        event.registerEntityRenderer(EntityType.HUSK, HuskPursuitRenderer::new);
        event.registerEntityRenderer(EntityType.DROWNED, DrownedPursuitRenderer::new);
    }

    @SubscribeEvent
    public static void registerParticleProviders(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ZombiePursuitParticles.VOMIT.get(), VomitParticle.Provider::new);
    }

    @SubscribeEvent
    public static void registerGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(ZombiePursuitMod.MOD_ID, "zombie_vision"),
                ZombieVisionOverlay::render);
    }

    @SubscribeEvent
    public static void addFocusLayers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            EntityRenderer<?> renderer = event.getSkin(skin);
            if (renderer instanceof LivingEntityRenderer<?, ?> living
                    && living.getModel() instanceof HeadedModel) {
                addFocusLayer(living);
            }
        }

        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            EntityRenderer<?> renderer = event.getRenderer(type);
            if (renderer instanceof LivingEntityRenderer<?, ?> living
                    && living.getModel() instanceof HeadedModel) {
                addFocusLayer(living);
            }
        }
    }

    private static void addFocusLayer(LivingEntityRenderer<?, ?> living) {
        living.addLayer(new TargetFocusLayer(living));
    }
}
