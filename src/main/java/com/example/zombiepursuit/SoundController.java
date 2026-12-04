package com.example.zombiepursuit;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.PlayLevelSoundEvent.AtEntity;
import net.neoforged.neoforge.event.PlayLevelSoundEvent.AtPosition;

public final class SoundController {
   private static final String WAS_BURNING = "zombie_pursuit.was_burning";
   private static final String RAGE_ACTIVE = "zombie_pursuit.rage_active";
   private static final String RAGE_TIMER = "zombie_pursuit.rage_timer";
   private static final String IGNITE_TIMER = "zombie_pursuit.ignite_timer";
   private static final String PHASE = "zombie_pursuit.phase";
   private static final int RAGE_TIMER_MIN = 30;
   private static final int RAGE_TIMER_MAX = 60;
   private static final int IGNITE_TIMER_MIN = 43;
   private static final int IGNITE_TIMER_MAX = 63;
   private static final Map<Zombie, Boolean> CHASING = Collections.synchronizedMap(new WeakHashMap<>());
   private static final Map<Zombie, Boolean> BURNING = Collections.synchronizedMap(new WeakHashMap<>());

   private SoundController() {
   }

   public static void chase(Zombie zombie) {
      try {
         CHASING.put(zombie, Boolean.TRUE);
         ZombiePursuitEvents.setChasingPublic(zombie, true);
         ZombiePursuitEvents.setMovementSpeedPublic(zombie, (Double)ZombiePursuitConfig.CHASE_SPEED.get());
         CompoundTag data = ZombiePursuitData.of(zombie);
         boolean rageActive = data.getBoolean("zombie_pursuit.rage_active");
         int rageTimer = data.getInt("zombie_pursuit.rage_timer");
         if (rageActive && rageTimer > 0) {
            data.putInt("zombie_pursuit.rage_timer", rageTimer - 1);
         } else {
            play(zombie, (SoundEvent)ZombiePursuitSounds.ZOMBIE_RAGE.get());
            data.putBoolean("zombie_pursuit.rage_active", true);
            data.putInt("zombie_pursuit.rage_timer", 30 + zombie.getRandom().nextInt(31));
         }

         suppressAmbient(zombie);
      } catch (Throwable var4) {
      }
   }

   public static void calm(Zombie zombie) {
      try {
         CHASING.remove(zombie);
         BURNING.remove(zombie);
         CompoundTag data = ZombiePursuitData.of(zombie);
         data.putBoolean("zombie_pursuit.rage_active", false);
         data.putInt("zombie_pursuit.rage_timer", 0);
         setAmbientTimer(zombie, 0);
      } catch (Throwable var2) {
      }
   }

   public static void suppress(Zombie zombie) {
      try {
         suppressAmbient(zombie);
      } catch (Throwable var2) {
      }
   }

   public static void burning(Zombie zombie, CompoundTag data) {
      try {
         BURNING.put(zombie, Boolean.TRUE);
         boolean wasBurning = data.getBoolean("zombie_pursuit.was_burning");
         if (!wasBurning) {
            play(zombie, (SoundEvent)ZombiePursuitSounds.ZOMBIE_IGNITE.get());
            data.putInt("zombie_pursuit.ignite_timer", 43 + zombie.getRandom().nextInt(21));
         } else {
            int igniteTimer = data.getInt("zombie_pursuit.ignite_timer");
            if (igniteTimer <= 0) {
               play(zombie, (SoundEvent)ZombiePursuitSounds.ZOMBIE_IGNITE.get());
               data.putInt("zombie_pursuit.ignite_timer", 43 + zombie.getRandom().nextInt(21));
            } else {
               data.putInt("zombie_pursuit.ignite_timer", igniteTimer - 1);
            }
         }

         data.putBoolean("zombie_pursuit.was_burning", true);
         data.putInt("zombie_pursuit.phase", 3);
         data.remove("zombie_pursuit.pause_ticks");
         ZombiePursuitEvents.setChasingPublic(zombie, false);
         ZombiePursuitEvents.setMovementSpeedPublic(zombie, (Double)ZombiePursuitConfig.BURNING_SPEED.get());
         zombie.setTarget(null);
      } catch (Throwable var4) {
      }
   }

   public static void handle(AtEntity event) {
   }

   public static void handlePosition(AtPosition event) {
      try {
         if (event.getSound() == null) {
            return;
         }

         SoundEvent sound = (SoundEvent)event.getSound().value();
         if (isIdleSound(sound)) {
            if (isNearAnyMatching(CHASING, event.getPosition())) {
               event.setCanceled(true);
            }

            return;
         }

         if (isHurtSound(sound)) {
            if (isNearAnyMatching(BURNING, event.getPosition())) {
               event.setCanceled(true);
            }

            return;
         }

         if (sound == SoundEvents.FIRE_AMBIENT && isNearAnyMatching(BURNING, event.getPosition())) {
            event.setCanceled(true);
         }
      } catch (Throwable var2) {
      }
   }

   private static boolean isIdleSound(SoundEvent sound) {
      return sound == SoundEvents.ZOMBIE_AMBIENT || sound == SoundEvents.HUSK_AMBIENT || sound == SoundEvents.DROWNED_AMBIENT || sound == SoundEvents.DROWNED_AMBIENT_WATER;
   }

   private static boolean isHurtSound(SoundEvent sound) {
      return sound == SoundEvents.ZOMBIE_HURT || sound == SoundEvents.HUSK_HURT || sound == SoundEvents.DROWNED_HURT || sound == SoundEvents.DROWNED_HURT_WATER;
   }

   private static boolean isNearAnyMatching(Map<Zombie, Boolean> map, Vec3 pos) {
      synchronized (map) {
         for (Zombie z : map.keySet()) {
            if (z != null && z.isAlive()) {
               double dx = z.getX() - pos.x;
               double dy = z.getY() - pos.y;
               double dz = z.getZ() - pos.z;
               if (dx * dx + dy * dy + dz * dz <= 4.0) {
                  return true;
               }
            }
         }

         return false;
      }
   }

   private static void play(Zombie zombie, SoundEvent sound) {
      if (sound != null) {
         zombie.level().playSound(null, zombie.blockPosition(), sound, SoundSource.HOSTILE, 1.0F, 1.0F);
      }
   }

   private static void suppressAmbient(Zombie zombie) {
      setAmbientTimer(zombie, 40);
   }

   /**
    * {@code Mob.ambientSoundTime} is a public field, so this is a plain store.
    *
    * <p>It used to go through reflection: {@code findField} walked the class chain with
    * {@code getDeclaredField("ambientSoundTime")}, which threw one {@link NoSuchFieldException} per superclass
    * before finding it on {@code Mob}, then {@code setAccessible(true)} and a reflective write. This runs from
    * {@code SoundController.chase} → every tick for every chasing zombie, so a full stack trace was being
    * captured hundreds of times per tick — by far the largest per-tick cost in the mod.</p>
    */
   private static void setAmbientTimer(Zombie zombie, int value) {
      zombie.ambientSoundTime = value;
   }
}
