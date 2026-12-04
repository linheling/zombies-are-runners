package com.example.zombiepursuit;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "zombies_are_runners",
   value = {Dist.CLIENT},
   bus = EventBusSubscriber.Bus.GAME
)
public final class GlowEyeManager {
   private static final Map<Integer, GlowEyeParticle[]> ACTIVE = new HashMap<>();

   private GlowEyeManager() {
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent.Post event) {
      if (true) {
         Minecraft mc = Minecraft.getInstance();
         Zombie zombie = ZombieVisionClient.viewedZombie();
         if (mc.level != null && zombie != null) {
            ACTIVE.values().removeIf(arr -> !arr[0].isAlive());
            if (ZombiePursuitEvents.isChasing(zombie)) {
               Entity target = mc.level.getEntity(ZombieVision.targetId(zombie));
               if (target instanceof LivingEntity living && target != mc.player && !ACTIVE.containsKey(target.getId())) {
                  GlowEyeParticle[] eyes = new GlowEyeParticle[4];
                  int i = 0;

                  for (float side = -1.0F; side <= 1.0F; side += 2.0F) {
                     eyes[i++] = new GlowEyeParticle(mc.level, living, side, true);
                     eyes[i++] = new GlowEyeParticle(mc.level, living, side, false);
                  }

                  for (GlowEyeParticle p : eyes) {
                     mc.particleEngine.add(p);
                  }

                  ACTIVE.put(target.getId(), eyes);
                  return;
               }
            }
         } else {
            ACTIVE.clear();
         }
      }
   }
}
