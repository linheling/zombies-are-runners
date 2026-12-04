package com.example.zombiepursuit;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "zombies_are_runners",
   bus = EventBusSubscriber.Bus.GAME
)
public final class ClimbAnim {
   public static final int NONE = 0;
   public static final int FENCE_SCALE = 1;
   public static final int LEDGE_LEAP = 2;
   public static final int LEDGE_HANG = 3;
   public static final int LEDGE_PULL = 4;
   public static final int FENCE_MANTLE = 5;
   public static final int LEDGE_CROUCH = 6;
   public static final int RECOVER = 7;
   public static final int REACH = 8;
   public static final int RECOVER_TICKS = 40;
   private static final String RECOVER_KEY = "zombie_pursuit.recover_ticks";
   public static final ZombieChannel<Integer> DATA = ZombieChannel.counter("DATA");

   private ClimbAnim() {
   }

   private static boolean has(Zombie zombie) {
      ZombiePursuitData.Sync data = ZombiePursuitData.synced(zombie);
      return data != null && data.hasItem(DATA);
   }

   private static void ensure(Zombie zombie) {
      ZombiePursuitData.Sync data = ZombiePursuitData.synced(zombie);
      if (!data.hasItem(DATA)) {
         data.define(DATA, 0);
      }
   }

   @SubscribeEvent
   public static void onJoin(EntityJoinLevelEvent event) {
      if (event.getEntity() instanceof Zombie zombie) {
         ensure(zombie);
      }
   }

   public static void startRecover(Mob mob) {
      if (mob instanceof Zombie zombie && !zombie.level().isClientSide()) {
         ZombiePursuitData.of(zombie).putInt("zombie_pursuit.recover_ticks", 40);
         set(zombie, 7, 0.0F);
      }
   }

   public static boolean isRecovering(Zombie zombie) {
      return ZombiePursuitData.of(zombie).getInt("zombie_pursuit.recover_ticks") > 0;
   }

   @SubscribeEvent
   public static void onRecoverTick(EntityTickEvent.Post event) {
      if (event.getEntity() instanceof Zombie zombie && !zombie.level().isClientSide()) {
         int left = ZombiePursuitData.of(zombie).getInt("zombie_pursuit.recover_ticks");
         if (left <= 0) {
            return;
         }

         if (zombie.isAlive() && !ZombieClimbing.isClimbing(zombie) && !ZombieLedgeGrab.isBusy(zombie)) {
            if (--left <= 0) {
               ZombiePursuitData.of(zombie).remove("zombie_pursuit.recover_ticks");
               set(zombie, 0, 0.0F);
               return;
            }

            ZombiePursuitData.of(zombie).putInt("zombie_pursuit.recover_ticks", left);
            set(zombie, 7, 1.0F - (float)left / 40.0F);
            Vec3 motion = zombie.getDeltaMovement();
            zombie.setDeltaMovement(motion.x * 0.55, motion.y, motion.z * 0.55);
            return;
         }

         ZombiePursuitData.of(zombie).remove("zombie_pursuit.recover_ticks");
         return;
      }
   }

   public static void set(Mob mob, int state, float progress) {
      if (mob instanceof Zombie zombie) {
         ensure(zombie);
         int packed = state | Math.round(Mth.clamp(progress, 0.0F, 1.0F) * 100.0F) << 4;
         if ((Integer)ZombiePursuitData.synced(zombie).get(DATA) != packed) {
            ZombiePursuitData.synced(zombie).set(DATA, packed);
         }
      }
   }

   public static int state(Zombie zombie) {
      return has(zombie) ? (Integer)ZombiePursuitData.synced(zombie).get(DATA) & 15 : 0;
   }

   public static float progress(Zombie zombie) {
      return has(zombie) ? (float)((Integer)ZombiePursuitData.synced(zombie).get(DATA) >> 4) / 100.0F : 0.0F;
   }
}
