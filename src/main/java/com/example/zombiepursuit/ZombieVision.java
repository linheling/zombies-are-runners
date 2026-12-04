package com.example.zombiepursuit;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "zombies_are_runners",
   bus = EventBusSubscriber.Bus.GAME
)
public final class ZombieVision {
   public static final ZombieChannel<Integer> TARGET_ID = ZombieChannel.counter("TARGET_ID");

   private ZombieVision() {
   }

   private static void ensure(Zombie zombie) {
      ZombiePursuitData.Sync data = ZombiePursuitData.synced(zombie);
      if (!data.hasItem(TARGET_ID)) {
         data.define(TARGET_ID, -1);
      }
   }

   public static int targetId(Zombie zombie) {
      ZombiePursuitData.Sync data = ZombiePursuitData.synced(zombie);
      return data.hasItem(TARGET_ID) ? (Integer)data.get(TARGET_ID) : -1;
   }

   @SubscribeEvent
   public static void onTick(EntityTickEvent.Post event) {
      if (event.getEntity() instanceof Zombie zombie) {
         ensure(zombie);
         if (!zombie.level().isClientSide()) {
            LivingEntity target = zombie.getTarget();
            int id = target != null && target.isAlive() ? target.getId() : -1;
            if ((Integer)ZombiePursuitData.synced(zombie).get(TARGET_ID) != id) {
               ZombiePursuitData.synced(zombie).set(TARGET_ID, id);
            }
         }
      }
   }
}
