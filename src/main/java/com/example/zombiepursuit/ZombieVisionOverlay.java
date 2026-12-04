package com.example.zombiepursuit;

import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.monster.Zombie;

/**
 * The zombie-vision screen wash: a red tint plus a pulsing blood-vessel overlay, drawn above the vignette.
 *
 * <p>1.20.1 also loaded a post-processing chain ({@code post/zombie_vision*.json}). 1.21 replaced the
 * post-chain format and moved it behind {@code PostChainConfig}, and the whole chain only ever applied a
 * constant colour convolution — equivalent to the tint below — so the port keeps the tint and drops the
 * shader. See PORTING.md.</p>
 */
public final class ZombieVisionOverlay {
    private static final ResourceLocation VESSELS =
            ResourceLocation.fromNamespaceAndPath(ZombiePursuitMod.ASSETS_ID, "textures/misc/zombie_vessels.png");

    private static float sick;
    private static float rage;
    private static long last = Util.getMillis();

    private ZombieVisionOverlay() {
    }

    public static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        long now = Util.getMillis();
        float dt = Mth.clamp((float) (now - last) / 1000.0F, 0.0F, 0.1F);
        last = now;

        Zombie zombie = ZombieVisionClient.viewedZombie();
        float wantSick = zombie != null ? 1.0F : 0.0F;
        float wantRage = zombie != null && ZombiePursuitEvents.isChasing(zombie) ? 1.0F : 0.0F;
        sick = wantSick;
        rage = rage + (wantRage - rage) * Math.min(1.0F, dt * 9.0F);
        if (sick < 0.01F) {
            return;
        }

        boolean episode = zombie != null && ZombieSickness.type(zombie) != 0;
        float time = (float) now / 1000.0F;
        float rate = Mth.lerp(rage, 0.9F, 2.1F);
        float beat = (float) Math.pow((double) Math.max(0.0F, Mth.sin(time * (float) (Math.PI * 2) * rate)), 5.0);
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // Flat red wash (the old triangle fan used the same colour for centre and rim).
        float washA = sick * rage * (0.07F + 0.07F * beat);
        if (washA > 0.004F) {
            int alpha = Mth.clamp((int) (washA * 255.0F), 0, 255);
            graphics.fill(0, 0, width, height, alpha << 24 | 0xC7140D);
        }

        float vein = sick * (0.45F + 0.2F * rage + (episode ? 0.08F : 0.0F))
                + beat * 0.1F * (0.4F + 0.6F * rage) * sick;
        vein = Mth.clamp(vein, 0.0F, 1.0F);
        float grow = 1.0F + 0.03F * beat * (0.5F + rage);

        graphics.pose().pushPose();
        graphics.pose().translate((float) width / 2.0F, (float) height / 2.0F, 0.0F);
        graphics.pose().scale(grow, grow, 1.0F);
        graphics.pose().translate((float) (-width) / 2.0F, (float) (-height) / 2.0F, 0.0F);
        RenderSystem.setShaderColor(1.0F, 1.0F - 0.35F * rage, 1.0F - 0.35F * rage, vein);
        graphics.blit(VESSELS, 0, 0, width, height, 0.0F, 0.0F, 256, 256, 256, 256);
        graphics.pose().popPose();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }
}
