package com.example.zombiepursuit;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "zombies_are_runners",
   bus = EventBusSubscriber.Bus.GAME
)
public final class DiscHorde {
   public static final int TRIGGER_SECONDS = 43;
   public static final int TRIGGER_TICKS = 860;
   public static final int ZOMBIE_COUNT = 20;
   private static final int SPAWN_RADIUS_MIN = 16;
   private static final int SPAWN_RADIUS_MAX = 28;
   private static final int SPAWN_ATTEMPTS_PER_ZOMBIE = 12;
   private static final int VERTICAL_SEARCH = 6;
   private static final double STOP_DISTANCE = 2.5;
   private static final double PATH_SPEED = 1.25;
   private static final int REPATH_INTERVAL = 10;
   private static final String LURE_KEY = "zombie_pursuit.disc_lure";
   private static final String LURE_X = "zombie_pursuit.disc_x";
   private static final String LURE_Y = "zombie_pursuit.disc_y";
   private static final String LURE_Z = "zombie_pursuit.disc_z";
   private static final String LURE_UNTIL = "zombie_pursuit.disc_until";

   private DiscHorde() {
   }

   public static boolean isLured(Zombie zombie) {
      return ZombiePursuitData.of(zombie).getBoolean("zombie_pursuit.disc_lure");
   }

   public static void spawnHorde(ServerLevel level, BlockPos jukebox, long now) {
      level.playSound(null, jukebox, (SoundEvent)ZombiePursuitSounds.MEGA_MOB_INCOMING.get(), SoundSource.HOSTILE, 1.0F, 1.0F);
      long lureUntil = now + 4792L;
      int spawned = 0;
      int attempts = 0;
      int maxAttempts = 240;

      while (spawned < 20 && attempts < maxAttempts) {
         attempts++;
         BlockPos spot = findSpawnSpot(level, jukebox);
         if (spot != null) {
            Zombie zombie = (Zombie)EntityType.ZOMBIE.create(level);
            if (zombie != null) {
               zombie.moveTo(
                  (double)spot.getX() + 0.5, (double)spot.getY(), (double)spot.getZ() + 0.5, level.random.nextFloat() * 360.0F, 0.0F
               );
               if (level.noCollision(zombie)) {
                  zombie.finalizeSpawn(level, level.getCurrentDifficultyAt(spot), MobSpawnType.EVENT, null);
                  lure(zombie, jukebox, lureUntil);
                  level.addFreshEntity(zombie);
                  spawned++;
               }
            }
         }
      }
   }

   private static BlockPos findSpawnSpot(ServerLevel level, BlockPos jukebox) {
      double angle = level.random.nextDouble() * Math.PI * 2.0;
      double distance = 16.0 + level.random.nextDouble() * 12.0;
      int x = jukebox.getX() + (int)Math.round(Math.cos(angle) * distance);
      int z = jukebox.getZ() + (int)Math.round(Math.sin(angle) * distance);
      if (!level.isLoaded(new BlockPos(x, jukebox.getY(), z))) {
         return null;
      } else {
         for (int i = 0; i <= 12; i++) {
            int dy = i % 2 == 0 ? i / 2 : -((i + 1) / 2);
            BlockPos pos = new BlockPos(x, jukebox.getY() + dy, z);
            if (canStandAt(level, pos)) {
               return pos;
            }
         }

         return null;
      }
   }

   private static boolean canStandAt(ServerLevel level, BlockPos pos) {
      BlockPos below = pos.below();
      BlockPos above = pos.above();
      return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)
         && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
         && level.getBlockState(above).getCollisionShape(level, above).isEmpty()
         && level.getFluidState(pos).isEmpty()
         && level.getFluidState(above).isEmpty();
   }

   private static void lure(Zombie zombie, BlockPos jukebox, long until) {
      CompoundTag data = ZombiePursuitData.of(zombie);
      data.putBoolean("zombie_pursuit.disc_lure", true);
      data.putInt("zombie_pursuit.disc_x", jukebox.getX());
      data.putInt("zombie_pursuit.disc_y", jukebox.getY());
      data.putInt("zombie_pursuit.disc_z", jukebox.getZ());
      data.putLong("zombie_pursuit.disc_until", until);
   }

   private static void unlure(Zombie zombie) {
      CompoundTag data = ZombiePursuitData.of(zombie);
      data.remove("zombie_pursuit.disc_lure");
      data.remove("zombie_pursuit.disc_x");
      data.remove("zombie_pursuit.disc_y");
      data.remove("zombie_pursuit.disc_z");
      data.remove("zombie_pursuit.disc_until");
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onZombieTick(EntityTickEvent.Post event) {
      if (event.getEntity() instanceof Zombie zombie && !zombie.level().isClientSide() && zombie.isAlive()) {
         CompoundTag data = ZombiePursuitData.of(zombie);
         if (!data.getBoolean("zombie_pursuit.disc_lure")) {
            return;
         }

         if (!(Boolean)ZombiePursuitConfig.ENABLE_MOD.get()) {
            // Self-healing release: a horde lured before the master switch was thrown drops its lure on the next
            // tick instead of walking to a jukebox for the rest of its life.
            unlure(zombie);
            return;
         }

         Level level = zombie.level();
         BlockPos jukebox = new BlockPos(
            data.getInt("zombie_pursuit.disc_x"), data.getInt("zombie_pursuit.disc_y"), data.getInt("zombie_pursuit.disc_z")
         );
         if (level.getGameTime() <= data.getLong("zombie_pursuit.disc_until") && level.isLoaded(jukebox)) {
            BlockState state = level.getBlockState(jukebox);
            if (state.is(Blocks.JUKEBOX) && (Boolean)state.getValue(JukeboxBlock.HAS_RECORD)) {
               if (zombie.isOnFire()) {
                  return;
               }

               LivingEntity target = zombie.getTarget();
               if (target == null || !target.isAlive() || target instanceof Player p && (p.isCreative() || p.isSpectator())) {
                  AttributeInstance speed = zombie.getAttribute(Attributes.MOVEMENT_SPEED);
                  double chase = (Double)ZombiePursuitConfig.CHASE_SPEED.get();
                  if (speed != null && speed.getBaseValue() != chase) {
                     speed.setBaseValue(chase);
                  }

                  double cx = (double)jukebox.getX() + 0.5;
                  double cy = (double)jukebox.getY() + 1.0;
                  double cz = (double)jukebox.getZ() + 0.5;
                  if (zombie.distanceToSqr(cx, cy, cz) <= 6.25) {
                     zombie.getNavigation().stop();
                     ZombiePathfinding.clear(zombie);
                     return;
                  }

                  // isDone() means "I want a path" (empty navigator, or the last node was just walked), not "I may
                  // search now": the whole disc horde spawned on one tick used to repath on one tick together,
                  // and a jukebox behind a wall re-searched as fast as the partial path walked out.
                  if (zombie.getNavigation().isDone() && ZombiePathfinding.claimAttempt(zombie, 10)) {
                     Path path = zombie.getNavigation().createPath(cx, cy, cz, 1);
                     ZombiePathfinding.noteResult(zombie, path, 40);
                     if (path != null) {
                        zombie.getNavigation().moveTo(path, 1.25);
                     }
                  }

                  return;
               }

               return;
            }

            unlure(zombie);
            return;
         }

         unlure(zombie);
         return;
      }
   }
}
