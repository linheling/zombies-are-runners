package com.example.zombiepursuit;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Zombie;

public final class ZombieVisionClient {
   private ZombieVisionClient() {
   }

   public static Zombie viewedZombie() {
      Minecraft mc = Minecraft.getInstance();
      Entity cam = mc.getCameraEntity();
      if (mc.player != null && mc.player.isSpectator() && cam instanceof Zombie zombie && cam != mc.player && zombie.isAlive()) {
         return zombie;
      }

      return null;
   }

   public static boolean isFocusTarget(Entity entity) {
      Zombie zombie = viewedZombie();
      return zombie != null && zombie != entity && ZombiePursuitEvents.isChasing(zombie) && ZombieVision.targetId(zombie) == entity.getId();
   }
}
