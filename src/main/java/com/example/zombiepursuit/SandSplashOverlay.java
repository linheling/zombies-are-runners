package com.example.zombiepursuit;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Post;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "zombies_are_runners",
   value = {Dist.CLIENT},
   bus = EventBusSubscriber.Bus.GAME
)
public final class SandSplashOverlay {
   private static final int DURATION_TICKS = 200;
   private static final int BLOB_COUNT = 28;
   private static final int SAND_COLOR = 12759680;
   private static final int OIL_COLOR = 1707784;
   private static final int MAX_ALPHA = 235;
   private static final List<SandSplashOverlay.Blob> ACTIVE = new ArrayList<>();

   private SandSplashOverlay() {
   }

   public static void trigger() {
      trigger(false);
   }

   public static void trigger(boolean oil) {
      int color = oil ? 1707784 : 12759680;
      Random random = new Random();

      for (int i = 0; i < 28; i++) {
         ACTIVE.add(new SandSplashOverlay.Blob(random.nextFloat(), random.nextFloat(), 28 + random.nextInt(55), random.nextInt(10), color));
      }
   }

   @SubscribeEvent
   public static void onRenderOverlay(Post event) {
      if (VanillaGuiLayers.HOTBAR.equals(event.getName()) && !ACTIVE.isEmpty()) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.player != null && !mc.player.isSpectator()) {
            GuiGraphics graphics = event.getGuiGraphics();
            int width = graphics.guiWidth();
            int height = graphics.guiHeight();
            RenderSystem.enableBlend();
            ACTIVE.removeIf(blobx -> blobx.tick() >= 200 + blobx.delay);

            for (SandSplashOverlay.Blob blob : ACTIVE) {
               int age = blob.ticksAlive - blob.delay;
               if (age >= 0) {
                  float progress = (float)age / 200.0F;
                  if (!(progress > 1.0F)) {
                     float alpha = progress < 0.6F ? 1.0F : 1.0F - (progress - 0.6F) / 0.4F;
                     int argb = (int)(alpha * 235.0F) << 24 | blob.color;
                     int x = (int)(blob.x * (float)width) - blob.size / 2;
                     int y = (int)(blob.y * (float)height) - blob.size / 2;
                     graphics.fill(x, y, x + blob.size, y + blob.size, argb);
                  }
               }
            }

            RenderSystem.disableBlend();
         } else {
            ACTIVE.clear();
         }
      }
   }

   private static final class Blob {
      final float x;
      final float y;
      final int size;
      final int delay;
      final int color;
      int ticksAlive;

      Blob(float x, float y, int size, int delay, int color) {
         this.x = x;
         this.y = y;
         this.size = size;
         this.delay = delay;
         this.color = color;
      }

      int tick() {
         return ++this.ticksAlive;
      }
   }
}
