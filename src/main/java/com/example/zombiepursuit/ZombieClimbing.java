package com.example.zombiepursuit;

import com.example.zombiepursuit.compat.CrawlModCompat;
import com.example.zombiepursuit.compat.EnhancedAiCompat;
import com.example.zombiepursuit.compat.ModCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "zombies_are_runners",
   bus = EventBusSubscriber.Bus.GAME
)
public final class ZombieClimbing {
   private static final int PHASE_NONE = 0;
   private static final int PHASE_GRAB = 1;
   private static final int PHASE_SCALE = 2;
   private static final int PHASE_MANTLE = 3;
   private static final int PHASE_DESCEND = 4;
   private static final int MAX_STACK_HEIGHT = 32;
   private static final double MAX_RISE = 40.0;
   private static final int MAX_FALL_AFTER = 6;
   private static final int GRAB_MAX_TICKS = 10;
   private static final int STUCK_LIMIT = 10;
   private static final int TOTAL_TIMEOUT = 1200;
   private static final int DESCEND_MIN_HEIGHT = 2;
   private static final int DESCEND_TIMEOUT = 600;
   private static final int MANTLE_TIMEOUT = 40;
   private static final long FAIL_COOLDOWN = 100L;
   private static final long SUCCESS_COOLDOWN = 20L;
   private static final String PHASE = "zombie_pursuit.fc_phase";
   private static final String TICKS = "zombie_pursuit.fc_ticks";
   private static final String PHASE_TICKS = "zombie_pursuit.fc_phase_ticks";
   private static final String DIR_X = "zombie_pursuit.fc_dir_x";
   private static final String DIR_Z = "zombie_pursuit.fc_dir_z";
   private static final String COL_X = "zombie_pursuit.fc_col_x";
   private static final String COL_Z = "zombie_pursuit.fc_col_z";
   private static final String TOP_Y = "zombie_pursuit.fc_top_y";
   private static final String START_Y = "zombie_pursuit.fc_start_y";
   private static final String BEST_Y = "zombie_pursuit.fc_best_y";
   private static final String STUCK = "zombie_pursuit.fc_stuck";
   private static final String HURT_ROLLED = "zombie_pursuit.fc_hurt_rolled";
   private static final String DISABLED_UNTIL = "zombie_pursuit.climb_disabled_until";

   private ZombieClimbing() {
   }

   @SubscribeEvent
   public static void onZombieTick(EntityTickEvent.Post event) {
      if (!(event.getEntity() instanceof Zombie zombie) || zombie.level().isClientSide()) {
         return;
      }

      if (zombie.isAlive() && (Boolean)ZombiePursuitConfig.ENABLE_CLIMBING.get()) {
         if (isClimbing(zombie)) {
            tickClimb(zombie);
         } else if (!ZombieSickness.isFrozen(zombie)) {
            tryStart(zombie);
         }
      } else {
         if (isClimbing(zombie)) {
            abort(zombie, false);
         }
      }
   }

   @SubscribeEvent
   public static void onLivingAttack(LivingIncomingDamageEvent event) {
      if (event.getSource().getEntity() instanceof Zombie zombie && !zombie.level().isClientSide() && isClimbing(zombie)) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent
   public static void onJoin(EntityJoinLevelEvent event) {
      if (event.getEntity() instanceof Zombie zombie && !zombie.level().isClientSide() && isClimbing(zombie)) {
         ZombiePursuitData.of(zombie).putInt("zombie_pursuit.fc_phase", 0);
         zombie.setNoGravity(false);
      }
   }

   public static boolean isClimbing(Zombie zombie) {
      return ZombiePursuitData.of(zombie).getInt("zombie_pursuit.fc_phase") > 0;
   }

   public static boolean isClimbingTemporarilyDisabled(Zombie zombie) {
      CompoundTag data = ZombiePursuitData.of(zombie);
      return data.contains("zombie_pursuit.climb_disabled_until") && zombie.level().getGameTime() < data.getLong("zombie_pursuit.climb_disabled_until");
   }

   private static void tryStart(Zombie zombie) {
      // Stagger by entity id: with a herd spawned on the same tick, `tickCount & 1` made every one of them run
      // the column scan on the same tick, which is what turned a crowd into a periodic MSPT spike.
      if (((zombie.tickCount + zombie.getId()) & 1) == 0
         && ZombiePursuitEvents.isChasing(zombie)
         && zombie.onGround()
         && !zombie.isInWaterOrBubble()
         && !zombie.isPassenger()
         && !zombie.isOnFire()
         && !ZombieParkour.isJumping(zombie)
         && !ZombieLedgeGrab.isBusy(zombie)
         && !isClimbingTemporarilyDisabled(zombie)) {
         if (!ModCompat.CRAWLMOD_LOADED || !CrawlModCompat.isCrawling(zombie)) {
            LivingEntity target = zombie.getTarget();
            if (target != null && target.isAlive()) {
               double dx = target.getX() - zombie.getX();
               double dz = target.getZ() - zombie.getZ();
               if (!(dx * dx + dz * dz < 0.04)) {
                  int sx = dx >= 0.0 ? 1 : -1;
                  int sz = dz >= 0.0 ? 1 : -1;
                  boolean xMajor = Math.abs(dx) >= Math.abs(dz);
                  ZombieClimbing.Plan plan = xMajor ? planFor(zombie, sx, 0) : planFor(zombie, 0, sz);
                  double minor = xMajor ? Math.abs(dz) : Math.abs(dx);
                  if (plan == null && minor > 1.5) {
                     plan = xMajor ? planFor(zombie, 0, sz) : planFor(zombie, sx, 0);
                  }
                  if (plan == null) {
                     // Diagonal approach. On a physics structure the railing a zombie runs into is usually not on
                     // a world axis, so the four cardinal probes above miss it and the zombie never climbs even
                     // though the fence is right there.
                     plan = planFor(zombie, sx, sz);
                  }

                  if (plan != null) {
                     begin(zombie, plan);
                  }
               }
            }
         }
      }
   }

   private static ZombieClimbing.Plan planFor(Zombie zombie, int cx, int cz) {
      Level level = zombie.level();
      double half = (double)zombie.getBbWidth() * 0.5;
      int fx = Mth.floor(zombie.getX() + (double)cx * (half + 0.35));
      int fz = Mth.floor(zombie.getZ() + (double)cz * (half + 0.35));
      int y0 = Mth.floor(zombie.getY() + 0.05);
      int baseY = y0;
      BlockState baseState = StructureProbe.stateAt(level, new BlockPos(fx, y0, fz));
      if (!ClimbShared.isClimbable(baseState)) {
         if (!ClimbShared.isSolidStep(level, new BlockPos(fx, y0, fz))
            || !ClimbShared.isClimbable(StructureProbe.stateAt(level, new BlockPos(fx, y0 + 1, fz)))
            || zombie.getBbHeight() < 1.2F) {
            return null;
         }

         baseY = y0 + 1;
      }

      int topBlockY = baseY;

      while (topBlockY - baseY < 32 && ClimbShared.isClimbable(StructureProbe.stateAt(level, new BlockPos(fx, topBlockY + 1, fz)))) {
         topBlockY++;
      }

      if (ClimbShared.isClimbable(StructureProbe.stateAt(level, new BlockPos(fx, topBlockY + 1, fz)))) {
         return null;
      } else {
         BlockState topState = StructureProbe.stateAt(level, new BlockPos(fx, topBlockY, fz));
         double topY = (double)topBlockY + ClimbShared.collisionTop(level, new BlockPos(fx, topBlockY, fz));
         double rise = topY - zombie.getY();
         if (rise < 0.9 || rise > 40.0) {
            return null;
         } else if (!ClimbShared.canOccupyAt(zombie, (double)fx + 0.5 + (double)cx * 0.2, topY + 0.02, (double)fz + 0.5 + (double)cz * 0.2)) {
            return null;
         } else {
            return !hasLanding(zombie, fx, fz, cx, cz, topY) ? null : new ZombieClimbing.Plan(cx, cz, fx, fz, topY);
         }
      }
   }

   private static boolean hasLanding(Zombie zombie, int fx, int fz, int cx, int cz, double topY) {
      Level level = zombie.level();

      for (int k = 1; k <= 2; k++) {
         int lx = fx + cx * k;
         int lz = fz + cz * k;
         if (!ClimbShared.isClimbable(StructureProbe.stateAt(level, new BlockPos(lx, Mth.floor(topY), lz)))) {
            for (int y = Mth.floor(topY) + 1; y >= Mth.floor(topY) - 6; y--) {
               BlockPos ground = new BlockPos(lx, y, lz);
               BlockState state = StructureProbe.stateAt(level, ground);
               if (StructureProbe.solidAt(level, ground)) {
                  double surface = StructureProbe.surfaceY(level, ground);
                  if (surface <= topY + 0.6 && ClimbShared.canOccupyAt(zombie, (double)lx + 0.5, surface, (double)lz + 0.5)) {
                     return true;
                  }
                  break;
               }

               if (StructureProbe.hasFluidAt(level, ground)) {
                  break;
               }
            }
         }
      }

      return false;
   }

   private static void begin(Zombie zombie, ZombieClimbing.Plan plan) {
      EnhancedAiCompat.stopBlockBreaking(zombie);
      CompoundTag data = ZombiePursuitData.of(zombie);
      data.putInt("zombie_pursuit.fc_phase", 1);
      data.putInt("zombie_pursuit.fc_ticks", 0);
      data.putInt("zombie_pursuit.fc_phase_ticks", 0);
      data.putInt("zombie_pursuit.fc_dir_x", plan.cx());
      data.putInt("zombie_pursuit.fc_dir_z", plan.cz());
      data.putInt("zombie_pursuit.fc_col_x", plan.colX());
      data.putInt("zombie_pursuit.fc_col_z", plan.colZ());
      data.putDouble("zombie_pursuit.fc_top_y", plan.topY());
      data.putDouble("zombie_pursuit.fc_start_y", zombie.getY());
      data.putDouble("zombie_pursuit.fc_best_y", zombie.getY());
      data.putInt("zombie_pursuit.fc_stuck", 0);
      data.putBoolean("zombie_pursuit.fc_hurt_rolled", false);
      ClimbShared.freeze(zombie);
      ClimbAnim.set(zombie, 1, 0.0F);
   }

   private static void tickClimb(Zombie zombie) {
      CompoundTag data = ZombiePursuitData.of(zombie);
      int phase = data.getInt("zombie_pursuit.fc_phase");
      int ticks = data.getInt("zombie_pursuit.fc_ticks") + 1;
      int phaseTicks = data.getInt("zombie_pursuit.fc_phase_ticks") + 1;
      data.putInt("zombie_pursuit.fc_ticks", ticks);
      data.putInt("zombie_pursuit.fc_phase_ticks", phaseTicks);
      int cx = data.getInt("zombie_pursuit.fc_dir_x");
      int cz = data.getInt("zombie_pursuit.fc_dir_z");
      double centerX = (double)data.getInt("zombie_pursuit.fc_col_x") + 0.5;
      double centerZ = (double)data.getInt("zombie_pursuit.fc_col_z") + 0.5;
      double topY = data.getDouble("zombie_pursuit.fc_top_y");
      if (ticks > 1200 && phase != 1 && phase != 4) {
         startDescend(zombie, data, cx, cz);
      } else if (!zombie.isOnFire() && !zombie.isInWaterOrBubble() && !zombie.isPassenger() && (!ModCompat.CRAWLMOD_LOADED || !CrawlModCompat.isCrawling(zombie))) {
         double along = (zombie.getX() - centerX) * (double)cx + (zombie.getZ() - centerZ) * (double)cz;
         double side = Math.abs((zombie.getX() - centerX) * (double)cz) + Math.abs((zombie.getZ() - centerZ) * (double)cx);
         if (!(along < -1.6) && !(side > 1.2)) {
            if (zombie.hurtTime > 0 && !data.getBoolean("zombie_pursuit.fc_hurt_rolled")) {
               data.putBoolean("zombie_pursuit.fc_hurt_rolled", true);
               if (zombie.getRandom().nextFloat() < 0.35F) {
                  abort(zombie, true);
                  return;
               }
            }

            // Sustained phase: the melee goal is locked out (no path is created that would need clearing), so only
            // dampen movement here. Freezing the navigation every tick used to pay an A* per search interval.
            ZombieActionLock.lock(zombie, 4);
            ClimbShared.hold(zombie);
            EnhancedAiCompat.stopBlockBreaking(zombie);
            zombie.swinging = false;
            zombie.swingTime = 0;
            ClimbShared.faceYaw(zombie, ClimbShared.yawOf((double)cx, (double)cz), 30.0F);
            switch (phase) {
               case 1:
                  tickGrab(zombie, data, cx, cz, centerX, centerZ, phaseTicks);
                  break;
               case 2:
                  tickScale(zombie, data, cx, cz, centerX, centerZ, topY, ticks);
                  break;
               case 3:
                  tickMantle(zombie, data, cx, cz, centerX, centerZ, topY, phaseTicks);
                  break;
               case 4:
                  tickDescend(zombie, data, cx, cz, centerX, centerZ, phaseTicks);
                  break;
               default:
                  abort(zombie, false);
            }
         } else {
            abort(zombie, true);
         }
      } else {
         abort(zombie, true);
      }
   }

   private static void tickGrab(Zombie zombie, CompoundTag data, int cx, int cz, double centerX, double centerZ, int phaseTicks) {
      double lateral = lateralCorrection(zombie, cx, cz, centerX, centerZ);
      zombie.setDeltaMovement((double)cx * 0.1 + (cx == 0 ? lateral : 0.0), zombie.getDeltaMovement().y, (double)cz * 0.1 + (cz == 0 ? lateral : 0.0));
      ClimbAnim.set(zombie, 1, 0.0F);
      if (phaseTicks >= 3 && zombie.horizontalCollision) {
         enter(zombie, data, 2);
         zombie.setNoGravity(true);
      } else if (phaseTicks >= 10) {
         abort(zombie, true);
      }
   }

   private static void tickScale(Zombie zombie, CompoundTag data, int cx, int cz, double centerX, double centerZ, double topY, int ticks) {
      double y = zombie.getY();
      double best = data.getDouble("zombie_pursuit.fc_best_y");
      if (y > best + 0.01) {
         data.putDouble("zombie_pursuit.fc_best_y", y);
         data.putInt("zombie_pursuit.fc_stuck", 0);
      } else {
         int stuck = data.getInt("zombie_pursuit.fc_stuck") + 1;
         data.putInt("zombie_pursuit.fc_stuck", stuck);
         if (stuck >= 10) {
            startDescend(zombie, data, cx, cz);
            return;
         }
      }

      if (zombie.onGround() && y - data.getDouble("zombie_pursuit.fc_start_y") > 0.6) {
         finish(zombie, 0.0, 0.0);
      } else if (y >= topY - 0.35) {
         enter(zombie, data, 3);
      } else {
         double personality = ClimbShared.personality(zombie);
         double pace = 0.9 + personality * 0.25;
         double ramp = Mth.clamp((double)data.getInt("zombie_pursuit.fc_phase_ticks") / 5.0, 0.3, 1.0);
         double rhythm = 0.62 + 0.38 * Math.abs(Math.sin((double)ticks * 0.39 + personality * 6.0));
         double slow = Mth.clamp((topY - 0.2 - y) / 0.6, 0.55, 1.0);
         double vy = 0.15 * pace * ramp * rhythm * slow;
         double lateral = lateralCorrection(zombie, cx, cz, centerX, centerZ);
         zombie.setDeltaMovement((double)cx * 0.05 + (cx == 0 ? lateral : 0.0), vy, (double)cz * 0.05 + (cz == 0 ? lateral : 0.0));
         double rise = Math.max(1.0, topY - data.getDouble("zombie_pursuit.fc_start_y"));
         ClimbAnim.set(zombie, 1, (float)((y - data.getDouble("zombie_pursuit.fc_start_y")) / rise));
      }
   }

   private static void tickMantle(Zombie zombie, CompoundTag data, int cx, int cz, double centerX, double centerZ, double topY, int phaseTicks) {
      if (phaseTicks > 40) {
         startDescend(zombie, data, cx, cz);
      } else {
         double y = zombie.getY();
         double remaining = topY + 0.06 - y;
         double vy = remaining > 0.01 ? Mth.clamp(remaining * 0.3, 0.05, 0.22) : 0.0;
         boolean over = y >= topY + 0.005;
         double forward = over ? 0.14 : 0.04;
         double lateral = lateralCorrection(zombie, cx, cz, centerX, centerZ);
         zombie.setDeltaMovement((double)cx * forward + (cx == 0 ? lateral : 0.0), vy, (double)cz * forward + (cz == 0 ? lateral : 0.0));
         double along = (zombie.getX() - centerX) * (double)cx + (zombie.getZ() - centerZ) * (double)cz;
         ClimbAnim.set(zombie, 5, (float)Mth.clamp((along + 0.5) / 0.8, 0.0, 1.0));
         if (over && along > 0.3) {
            finish(zombie, (double)cx * 0.12, (double)cz * 0.12);
         }
      }
   }

   private static double lateralCorrection(Zombie zombie, int cx, int cz, double centerX, double centerZ) {
      double offset = cx != 0 ? centerZ - zombie.getZ() : centerX - zombie.getX();
      return Mth.clamp(offset * 0.3, -0.06, 0.06);
   }

   private static void enter(Zombie zombie, CompoundTag data, int phase) {
      data.putInt("zombie_pursuit.fc_phase", phase);
      data.putInt("zombie_pursuit.fc_phase_ticks", 0);
   }

   private static void finish(Zombie zombie, double vx, double vz) {
      release(zombie);
      zombie.setDeltaMovement(vx, 0.0, vz);
      zombie.fallDistance = 0.0F;
      setCooldown(zombie, 20L);
      ClimbAnim.startRecover(zombie);
   }

   private static void startDescend(Zombie zombie, CompoundTag data, int cx, int cz) {
      double height = zombie.getY() - data.getDouble("zombie_pursuit.fc_start_y");
      if (height > 2.0) {
         enter(zombie, data, 4);
         zombie.setNoGravity(true);
      } else {
         jumpOff(zombie, cx, cz);
      }
   }

   private static void tickDescend(Zombie zombie, CompoundTag data, int cx, int cz, double centerX, double centerZ, int phaseTicks) {
      double startY = data.getDouble("zombie_pursuit.fc_start_y");
      double y = zombie.getY();
      if ((!zombie.onGround() || phaseTicks <= 2) && !(y <= startY + 0.08) && phaseTicks <= 600) {
         double personality = ClimbShared.personality(zombie);
         double rhythm = 0.65 + 0.35 * Math.abs(Math.sin((double)phaseTicks * 0.39 + personality * 6.0));
         double vy = -0.09 * (0.9 + personality * 0.2) * rhythm;
         double lateral = lateralCorrection(zombie, cx, cz, centerX, centerZ);
         zombie.setDeltaMovement((double)cx * 0.05 + (cx == 0 ? lateral : 0.0), vy, (double)cz * 0.05 + (cz == 0 ? lateral : 0.0));
         zombie.fallDistance = 0.0F;
         double total = Math.max(1.0, data.getDouble("zombie_pursuit.fc_top_y") - startY);
         ClimbAnim.set(zombie, 1, (float)Mth.clamp((y - startY) / total, 0.0, 1.0));
      } else {
         release(zombie);
         zombie.setDeltaMovement(0.0, 0.0, 0.0);
         zombie.fallDistance = 0.0F;
         setCooldown(zombie, 100L);
      }
   }

   private static void jumpOff(Zombie zombie, int cx, int cz) {
      release(zombie);
      zombie.setDeltaMovement((double)(-cx) * 0.3, 0.32, (double)(-cz) * 0.3);
      zombie.hasImpulse = true;
      zombie.fallDistance = 0.0F;
      setCooldown(zombie, 100L);
   }

   private static void abort(Zombie zombie, boolean failed) {
      release(zombie);
      if (failed) {
         setCooldown(zombie, 100L);
      }
   }

   private static void release(Zombie zombie) {
      CompoundTag data = ZombiePursuitData.of(zombie);
      data.putInt("zombie_pursuit.fc_phase", 0);
      data.remove("zombie_pursuit.fc_ticks");
      data.remove("zombie_pursuit.fc_phase_ticks");
      data.remove("zombie_pursuit.fc_dir_x");
      data.remove("zombie_pursuit.fc_dir_z");
      data.remove("zombie_pursuit.fc_col_x");
      data.remove("zombie_pursuit.fc_col_z");
      data.remove("zombie_pursuit.fc_top_y");
      data.remove("zombie_pursuit.fc_start_y");
      data.remove("zombie_pursuit.fc_best_y");
      data.remove("zombie_pursuit.fc_stuck");
      data.remove("zombie_pursuit.fc_hurt_rolled");
      zombie.setNoGravity(false);
      ClimbAnim.set(zombie, 0, 0.0F);
   }

   private static void setCooldown(Zombie zombie, long ticks) {
      ZombiePursuitData.of(zombie).putLong("zombie_pursuit.climb_disabled_until", zombie.level().getGameTime() + ticks);
   }

   private static record Plan(int cx, int cz, int colX, int colZ, double topY) {
   }
}
