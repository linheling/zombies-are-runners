package com.example.zombiepursuit;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingConversionEvent.Pre;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "zombies_are_runners",
   bus = EventBusSubscriber.Bus.GAME
)
public final class ZombieSwim {
   private static final double SWIM_SPEED = 0.18;
   private static final double SWIM_VERTICAL_SPEED = 0.045;
   private static final double SURFACE_RISE_SPEED = 0.12;
   private static final double DEPTH_HOLD_SPEED = 0.06;
   private static final double PREFERRED_DEPTH_BELOW_SURFACE = 1.0;
   private static final float MAX_TURN_PER_TICK = 25.0F;
   private static final int EXIT_PROBE_RADIUS = 2;

   private ZombieSwim() {
   }

   public static boolean isHumanSwimmer(Zombie zombie) {
      return zombie instanceof Drowned || (Boolean)ZombiePursuitConfig.ENABLE_HUMAN_SWIMMING.get();
   }

   public static boolean shouldHumanSwim(Zombie zombie) {
      if (!isHumanSwimmer(zombie)) {
         return false;
      } else {
         return !zombie.isAlive() ? false : isInWaterSafe(zombie);
      }
   }

   public static boolean isInWaterSafe(Zombie zombie) {
      return isSafeToReadWorld(zombie) ? zombie.isInWaterOrBubble() : zombie.isAddedToLevel() && zombie.isInWater();
   }

   private static boolean isSafeToReadWorld(Zombie zombie) {
      try {
         if (zombie.isAddedToLevel() && !zombie.isRemoved()) {
            Level level = zombie.level();
            if (level == null) {
               return false;
            } else {
               return level.isClientSide() || level instanceof ServerLevel serverLevel && serverLevel.getServer().isSameThread()
                  ? level.hasChunkAt(zombie.blockPosition())
                  : false;
            }
         } else {
            return false;
         }
      } catch (Throwable var3) {
         return false;
      }
   }

   public static boolean shouldLeanForward(Zombie zombie) {
      return shouldHumanSwim(zombie);
   }

   @SubscribeEvent(
      priority = EventPriority.HIGH
   )
   public static void onLivingConversion(Pre event) {
      if ((Boolean)ZombiePursuitConfig.ENABLE_HUMAN_SWIMMING.get()) {
         if (event.getEntity() instanceof Zombie) {
            event.setCanceled(true);
         }
      }
   }

   @SubscribeEvent
   public static void onZombieTick(EntityTickEvent.Post event) {
      if (event.getEntity() instanceof Zombie zombie) {
         if (zombie.isAlive()) {
            if (isHumanSwimmer(zombie)) {
               if (!isInWaterSafe(zombie)) {
                  clearSwimState(zombie);
               } else {
                  boolean poseChanged = zombie.getPose() != Pose.SWIMMING;
                  zombie.setSwimming(true);
                  zombie.setPose(Pose.SWIMMING);
                  zombie.setXRot(0.0F);
                  if (poseChanged) {
                     zombie.refreshDimensions();
                  }

                  if (!zombie.level().isClientSide()) {
                     if (!ZombieLedgeGrab.isBusy(zombie) && !ZombieClimbing.isClimbing(zombie) && !ZombieParkour.isJumping(zombie)) {
                        LivingEntity target = zombie.getTarget();
                        boolean hasTarget = target != null && target.isAlive();
                        double nx = 0.0;
                        double nz = 0.0;
                        double horizontalLen = 0.0;
                        if (hasTarget) {
                           Vec3 toTarget = target.position().subtract(zombie.position());
                           horizontalLen = Math.sqrt(toTarget.x * toTarget.x + toTarget.z * toTarget.z);
                           if (horizontalLen > 0.001) {
                              nx = toTarget.x / horizontalLen;
                              nz = toTarget.z / horizontalLen;
                           }
                        }

                        double vy = hasTarget ? computeVertical(zombie, target) : velocityTowardPreferredDepth(zombie, false);
                        Vec3 current = zombie.getDeltaMovement();
                        if (vy > 0.0 && current.y > vy) {
                           vy = current.y;
                        }

                        if (hasTarget) {
                           zombie.setDeltaMovement(nx * 0.18, vy, nz * 0.18);
                           if (horizontalLen > 0.001) {
                              float wanted = (float)(Math.atan2(-nx, nz) * (180.0 / Math.PI));
                              float diff = Mth.wrapDegrees(wanted - zombie.getYRot());
                              float yaw = zombie.getYRot() + Mth.clamp(diff, -25.0F, 25.0F);
                              zombie.setYRot(yaw);
                              zombie.setYBodyRot(yaw);
                              zombie.setYHeadRot(yaw);
                           }
                        } else {
                           zombie.setDeltaMovement(current.x * 0.9, vy, current.z * 0.9);
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static double computeVertical(Zombie zombie, LivingEntity target) {
      double targetMidY = target.getY() + (double)target.getBbHeight() * 0.5;
      double myMidY = zombie.getY() + (double)zombie.getBbHeight() * 0.5;
      if (isPlayerOnLand(target) && isNearWaterExit(zombie)) {
         return 0.12;
      } else if (!target.isInWaterOrBubble() && !target.isUnderWater()) {
         return velocityTowardPreferredDepth(zombie, false);
      } else {
         double dy = targetMidY - myMidY;
         if (Math.abs(dy) > 0.3) {
            double vy = Math.signum(dy) * 0.045;
            if (vy > 0.0) {
               vy = clampBelowSurface(zombie, vy);
            }

            return vy;
         } else {
            return 0.0;
         }
      }
   }

   private static double velocityTowardPreferredDepth(Zombie zombie, boolean allowSurface) {
      double surfaceY = findWaterSurfaceY(zombie);
      if (Double.isNaN(surfaceY)) {
         return 0.0;
      } else {
         double preferredY = surfaceY - 1.0;
         double myY = zombie.getY() + (double)zombie.getBbHeight() * 0.5;
         double dy = preferredY - myY;
         if (Math.abs(dy) < 0.15) {
            return 0.0;
         } else {
            double vy = Math.signum(dy) * 0.06;
            if (!allowSurface && vy > 0.0) {
               vy = clampBelowSurface(zombie, vy);
            }

            return vy;
         }
      }
   }

   private static double clampBelowSurface(Zombie zombie, double vy) {
      double surfaceY = findWaterSurfaceY(zombie);
      if (Double.isNaN(surfaceY)) {
         return vy;
      } else {
         double maxCenterY = surfaceY - 0.35;
         double myY = zombie.getY() + (double)zombie.getBbHeight() * 0.5;
         return myY >= maxCenterY ? Math.min(vy, 0.0) : vy;
      }
   }

   private static boolean isNearWaterExit(Zombie zombie) {
      Level level = zombie.level();
      BlockPos origin = BlockPos.containing(zombie.getX(), zombie.getY(), zombie.getZ());

      for (int dx = -2; dx <= 2; dx++) {
         for (int dz = -2; dz <= 2; dz++) {
            if (dx != 0 || dz != 0) {
               BlockPos feet = origin.offset(dx, 0, dz);

               for (int dy = -1; dy <= 1; dy++) {
                  BlockPos pos = feet.offset(0, dy, 0);
                  ZombieSwim.BlockStateOrFluid check = new ZombieSwim.BlockStateOrFluid(level, pos);
                  if (check.isDryStandable()) {
                     return true;
                  }
               }
            }
         }
      }

      return false;
   }

   private static double findWaterSurfaceY(Zombie zombie) {
      Level level = zombie.level();
      int x = BlockPos.containing(zombie.getX(), zombie.getY(), zombie.getZ()).getX();
      int z = BlockPos.containing(zombie.getX(), zombie.getY(), zombie.getZ()).getZ();
      int startY = (int)Math.floor(zombie.getY()) - 8;
      Integer topWaterY = null;

      for (int y = startY; y < startY + 48; y++) {
         FluidState fluid = level.getFluidState(new BlockPos(x, y, z));
         if (fluid.is(FluidTags.WATER) && fluid.getAmount() >= 8) {
            topWaterY = y;
         } else if (topWaterY != null) {
            return (double)topWaterY.intValue() + 1.0;
         }
      }

      return topWaterY != null ? (double)topWaterY.intValue() + 1.0 : Double.NaN;
   }

   private static void clearSwimState(Zombie zombie) {
      if (zombie.getPose() == Pose.SWIMMING || zombie.isSwimming()) {
         zombie.setSwimming(false);
         zombie.setPose(Pose.STANDING);
         zombie.refreshDimensions();
      }
   }

   private static boolean isPlayerOnLand(LivingEntity player) {
      return !player.isInWaterOrBubble() && !player.isUnderWater();
   }

   private static final class BlockStateOrFluid {
      private final Level level;
      private final BlockPos pos;

      private BlockStateOrFluid(Level level, BlockPos pos) {
         this.level = level;
         this.pos = pos;
      }

      private boolean isDryStandable() {
         FluidState fluid = this.level.getFluidState(this.pos);
         if (fluid.is(FluidTags.WATER) && fluid.getAmount() >= 4) {
            return false;
         } else {
            BlockState state = this.level.getBlockState(this.pos);
            if (!state.blocksMotion()) {
               return false;
            } else {
               FluidState above = this.level.getFluidState(this.pos.above());
               return !above.is(FluidTags.WATER) || above.getAmount() < 4;
            }
         }
      }
   }
}
