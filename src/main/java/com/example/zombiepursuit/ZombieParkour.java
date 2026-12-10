package com.example.zombiepursuit;

import net.minecraft.tags.EntityTypeTags;
import com.example.zombiepursuit.compat.CrawlModCompat;
import com.example.zombiepursuit.compat.EnhancedAiCompat;
import com.example.zombiepursuit.compat.ModCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "zombies_are_runners",
   bus = EventBusSubscriber.Bus.GAME
)
public final class ZombieParkour {
   private static final double MIN_GAP_DISTANCE = 1.0;
   private static final double MAX_GAP_DISTANCE = 5.0;
   private static final double GAP_SCAN_STEP = 0.25;
   private static final double MIN_GAP_DEPTH = 1.0;
   private static final double MAX_FALL_DISTANCE = 10.0;
   private static final double MAX_RISE_DISTANCE = 1.0;
   private static final double IMMEDIATE_GAP_MIN_DISTANCE = 0.35;
   private static final double IMMEDIATE_GAP_MAX_DISTANCE = 1.75;
   private static final int MIN_JUMP_TICKS = 5;
   private static final int MAX_JUMP_TICKS = 18;
   private static final double JUMP_TICKS_PER_BLOCK = 2.0;
   private static final double JUMP_ARC_BASE = 1.0;
   private static final double JUMP_ARC_PER_DISTANCE = 0.2;
   private static final double DOWNWARD_JUMP_MAX_HEIGHT = 10.0;
   private static final String JUMPING_KEY = "zombie_pursuit.parkour_jumping";
   private static final String DOWNWARD_JUMP_KEY = "zombie_pursuit.parkour_downward_jump";
   private static final String JUMP_TICK_KEY = "zombie_pursuit.parkour_jump_tick";
   private static final String JUMP_DURATION_KEY = "zombie_pursuit.parkour_jump_duration";
   private static final String START_X_KEY = "zombie_pursuit.parkour_start_x";
   private static final String START_Y_KEY = "zombie_pursuit.parkour_start_y";
   private static final String START_Z_KEY = "zombie_pursuit.parkour_start_z";
   private static final String TARGET_X_KEY = "zombie_pursuit.parkour_target_x";
   private static final String TARGET_Y_KEY = "zombie_pursuit.parkour_target_y";
   private static final String TARGET_Z_KEY = "zombie_pursuit.parkour_target_z";

   private ZombieParkour() {
   }

   @SubscribeEvent
   public static void onMobTick(EntityTickEvent.Post event) {
      if (event.getEntity() instanceof Mob mob) {
         if (!mob.level().isClientSide() && mob.isAlive()) {
            if (mob.getType().is(EntityTypeTags.UNDEAD)) {
               if (isJumping(mob)) {
                  tickJump(mob);
               } else if (!ZombieSickness.isFrozen(mob)) {
                  if ((Boolean)ZombiePursuitConfig.ENABLE_PARKOUR.get()) {
                     if (mob instanceof Zombie zombie && !ZombiePursuitEvents.isChasing(zombie)) {
                        return;
                     }

                     LivingEntity target = mob.getTarget();
                     if (target != null && target.isAlive()) {
                        if (mob.onGround()) {
                           if (mob instanceof Zombie zombie && ZombieClimbing.isClimbing(zombie)) {
                              return;
                           }

                           if (!ModCompat.CRAWLMOD_LOADED || !CrawlModCompat.isCrawling(mob)) {
                              if (!ZombieLedgeGrab.isBusy(mob)) {
                                 Vec3 direction = getTargetDirection(mob, target);
                                 if (direction != null) {
                                    if (isAtJumpEdge(mob, target)) {
                                       Vec3 landing = findLandingSpot(mob, direction, target);
                                       if (landing != null) {
                                          startJump(mob, landing, false);
                                       } else {
                                          double verticalDifference = mob.getY() - target.getY();
                                          if (verticalDifference > 0.0 && verticalDifference <= 10.0) {
                                             Vec3 downwardLanding = findDownwardLandingSpot(mob, direction, target);
                                             if (downwardLanding != null) {
                                                startJump(mob, downwardLanding, true);
                                             }
                                          }
                                       }
                                    }
                                 }
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   @SubscribeEvent
   public static void onLivingAttack(LivingIncomingDamageEvent event) {
      if (event.getSource().getEntity() instanceof Mob mob) {
         if (!mob.level().isClientSide()) {
            if (isJumping(mob)) {
               event.setCanceled(true);
            }
         }
      }
   }

   @SubscribeEvent
   public static void onLivingFall(LivingFallEvent event) {
      if (event.getEntity() instanceof Mob mob) {
         if (!mob.level().isClientSide()) {
            if (isJumping(mob)) {
               event.setCanceled(true);
            }
         }
      }
   }

   private static boolean isAtJumpEdge(Mob mob, LivingEntity target) {
      Vec3 direction = getTargetDirection(mob, target);
      if (direction == null) {
         return false;
      } else {
         int groundY = BlockPos.containing(mob.getX(), mob.getY() - 0.1, mob.getZ()).getY();
         return hasImmediateGap(mob, direction, groundY);
      }
   }

   private static boolean hasImmediateGap(Mob mob, Vec3 direction, int groundY) {
      Vec3 forward = new Vec3(direction.x, 0.0, direction.z);
      Vec3 side = new Vec3(-forward.z, 0.0, forward.x);
      double[] sideOffsets = new double[]{-0.35, 0.0, 0.35};

      for (double distance = 0.35; distance <= 1.75; distance += 0.15) {
         for (double sideOffset : sideOffsets) {
            double x = mob.getX() + forward.x * distance + side.x * sideOffset;
            double z = mob.getZ() + forward.z * distance + side.z * sideOffset;
            BlockPos position = BlockPos.containing(x, (double)groundY, z);
            if (isDeepGap(mob, position)) {
               return true;
            }
         }
      }

      return false;
   }

   private static boolean isDeepGap(Mob mob, BlockPos position) {
      if (StructureProbe.blocksMotionAt(mob.level(), position)) {
         return false;
      } else {
         for (int depth = 1; depth <= 1; depth++) {
            BlockPos below = position.below(depth);
            if (StructureProbe.blocksMotionAt(mob.level(), below)) {
               return false;
            }
         }

         return true;
      }
   }

   public static boolean isJumping(Mob mob) {
      return ZombiePursuitData.of(mob).getBoolean("zombie_pursuit.parkour_jumping");
   }

   private static Vec3 snapToBlockCenter(double x, double y, double z) {
      BlockPos pos = BlockPos.containing(x, y, z);
      return new Vec3((double)pos.getX() + 0.5, y, (double)pos.getZ() + 0.5);
   }

   private static Vec3 findDownwardLandingSpot(Mob mob, Vec3 direction, LivingEntity target) {
      double maxHorizontal = Math.min(5.0, horizontalDistance(mob.getX(), mob.getZ(), target.getX(), target.getZ()));
      double currentDistance = horizontalDistance(mob.getX(), mob.getZ(), target.getX(), target.getZ());

      for (double distance = maxHorizontal; distance >= 1.0; distance -= 0.25) {
         double x = mob.getX() + direction.x * distance;
         double z = mob.getZ() + direction.z * distance;
         if (isGenuineGapAlongPath(mob, direction, distance)) {
            double maximumDrop = Math.min(10.0, mob.getY() - target.getY());

            for (double drop = 1.0; drop <= maximumDrop; drop++) {
               double landingY = mob.getY() - drop;
               Vec3 snapped = snapToBlockCenter(x, landingY, z);
               if (isValidLandingSpot(mob, snapped.x, snapped.y, snapped.z)) {
                  double distanceToTarget = horizontalDistance(snapped.x, snapped.z, target.getX(), target.getZ());
                  if (!(distanceToTarget >= currentDistance)) {
                     return snapped;
                  }
               }
            }
         }
      }

      return null;
   }

   private static Vec3 findLandingSpot(Mob mob, Vec3 direction, LivingEntity target) {
      double currentDistanceSq = mob.distanceToSqr(target.getX(), target.getY(), target.getZ());

      for (double distance = 5.0; distance >= 1.0; distance -= 0.25) {
         double x = mob.getX() + direction.x * distance;
         double z = mob.getZ() + direction.z * distance;

         for (double dy = 1.0; dy >= -10.0; dy--) {
            double landingY = mob.getY() + dy;
            Vec3 snapped = snapToBlockCenter(x, landingY, z);
            if (isValidLandingSpot(mob, snapped.x, snapped.y, snapped.z) && isGenuineGapAlongPath(mob, direction, distance)) {
               double landingDistanceSq = snapped.distanceToSqr(target.getX(), target.getY(), target.getZ());
               if (!(landingDistanceSq >= currentDistanceSq)) {
                  return snapped;
               }
            }
         }
      }

      return null;
   }

   private static boolean isGenuineGapAlongPath(Mob mob, Vec3 direction, double landingDistance) {
      double gapStart = -1.0;

      for (double distance = 0.3; distance < landingDistance; distance += 0.25) {
         if (isGapDeepEnoughAt(mob, direction, distance)) {
            if (gapStart < 0.0) {
               gapStart = distance;
            }
         } else if (gapStart >= 0.0) {
            if (distance - gapStart >= 0.95) {
               return true;
            }

            gapStart = -1.0;
         }
      }

      return gapStart >= 0.0 && landingDistance - gapStart >= 0.95;
   }

   private static boolean isGapDeepEnoughAt(Mob mob, Vec3 direction, double distance) {
      double x = mob.getX() + direction.x * distance;
      double z = mob.getZ() + direction.z * distance;
      BlockPos position = BlockPos.containing(x, mob.getY() - 0.1, z);
      return isDeepGap(mob, position);
   }

   private static boolean isValidLandingSpot(Mob mob, double x, double y, double z) {
      BlockPos feet = BlockPos.containing(x, y, z);
      BlockPos ground = feet.below();
      if (!StructureProbe.blocksMotionAt(mob.level(), ground)) {
         return false;
      } else if (StructureProbe.blocksMotionAt(mob.level(), feet)) {
         return false;
      } else {
         double halfWidth = (double)mob.getBbWidth() * 0.5;
         double height = (double)mob.getBbHeight();
         AABB box = new AABB(x - halfWidth, y, z - halfWidth, x + halfWidth, y + height, z + halfWidth);
         return StructureProbe.canOccupy(mob, box);
      }
   }

   private static void startJump(Mob mob, Vec3 landing, boolean downward) {
      if (!ZombieLedgeGrab.isBusy(mob)) {
         double horizontalDistance = horizontalDistance(mob.getX(), mob.getZ(), landing.x, landing.z);
         int jumpDuration = (int)Math.round(5.0 + horizontalDistance * 2.0);
         if (downward) {
            double verticalDrop = Math.max(1.0, mob.getY() - landing.y);
            jumpDuration = (int)Math.round((double)jumpDuration + verticalDrop * 0.5);
         }

         jumpDuration = Math.max(5, Math.min(18, jumpDuration));
         EnhancedAiCompat.stopBlockBreaking(mob);
         CompoundTag data = ZombiePursuitData.of(mob);
         data.putBoolean("zombie_pursuit.parkour_jumping", true);
         data.putBoolean("zombie_pursuit.parkour_downward_jump", downward);
         data.putInt("zombie_pursuit.parkour_jump_tick", 0);
         data.putInt("zombie_pursuit.parkour_jump_duration", jumpDuration);
         data.putDouble("zombie_pursuit.parkour_start_x", mob.getX());
         data.putDouble("zombie_pursuit.parkour_start_y", mob.getY());
         data.putDouble("zombie_pursuit.parkour_start_z", mob.getZ());
         data.putDouble("zombie_pursuit.parkour_target_x", landing.x);
         data.putDouble("zombie_pursuit.parkour_target_y", landing.y);
         data.putDouble("zombie_pursuit.parkour_target_z", landing.z);
         mob.swinging = false;
         mob.swingTime = 0;
         ClimbShared.freeze(mob);
         mob.setDeltaMovement(0.0, 0.0, 0.0);
      }
   }

   private static void tickJump(Mob mob) {
      if (ZombieLedgeGrab.isBusy(mob)) {
         stopJump(mob);
      } else {
         CompoundTag data = ZombiePursuitData.of(mob);
         int tick = data.getInt("zombie_pursuit.parkour_jump_tick");
         int duration = data.getInt("zombie_pursuit.parkour_jump_duration");
         double startX = data.getDouble("zombie_pursuit.parkour_start_x");
         double startY = data.getDouble("zombie_pursuit.parkour_start_y");
         double startZ = data.getDouble("zombie_pursuit.parkour_start_z");
         double targetX = data.getDouble("zombie_pursuit.parkour_target_x");
         double targetY = data.getDouble("zombie_pursuit.parkour_target_y");
         double targetZ = data.getDouble("zombie_pursuit.parkour_target_z");
         boolean downward = data.getBoolean("zombie_pursuit.parkour_downward_jump");
         mob.swinging = false;
         mob.swingTime = 0;
         // The jump drives the mob by hand, so keep the melee goal from requesting a path at all; the old per tick
         // navigation stop only cleared the path after the goal had already searched for one.
         ZombieActionLock.lock(mob, 4);
         EnhancedAiCompat.stopBlockBreaking(mob);
         double progress = Math.max(0.0, Math.min(1.0, (double)tick / (double)Math.max(1, duration)));
         double desiredX = startX + (targetX - startX) * progress;
         double desiredZ = startZ + (targetZ - startZ) * progress;
         double horizontalDistance = horizontalDistance(startX, startZ, targetX, targetZ);
         double heightDifference = targetY - startY;
         double jumpArc = 1.0 + horizontalDistance * 0.2;
         double arc = progress * (1.0 - progress);
         double desiredY;
         if (downward) {
            double downwardArc = Math.min(1.5, jumpArc);
            desiredY = startY + heightDifference * progress + downwardArc * 2.0 * arc;
         } else {
            desiredY = startY + heightDifference * progress + jumpArc * 4.0 * arc;
         }

         double fromX = mob.getX();
         double fromY = mob.getY();
         double fromZ = mob.getZ();
         Vec3 delta = new Vec3(desiredX - fromX, desiredY - fromY, desiredZ - fromZ);
         mob.move(MoverType.SELF, delta);
         mob.setDeltaMovement(0.0, 0.0, 0.0);
         if (!StructureProbe.canOccupy(mob, mob.getBoundingBox().deflate(0.05))) {
            finishJump(mob);
         } else {
            double movedSq = mob.distanceToSqr(fromX, fromY, fromZ);
            double wantedSq = delta.lengthSqr();
            if (wantedSq > 0.04 && movedSq < wantedSq * 0.15) {
               finishJump(mob);
            } else {
               float yaw = (float)(Math.atan2(-(targetX - startX), targetZ - startZ) * 180.0 / Math.PI);
               mob.setYRot(yaw);
               mob.setYBodyRot(yaw);
               mob.setYHeadRot(yaw);
               if (tick >= duration) {
                  finishJump(mob);
               } else {
                  data.putInt("zombie_pursuit.parkour_jump_tick", tick + 1);
               }
            }
         }
      }
   }

   private static void stopJump(Mob mob) {
      CompoundTag data = ZombiePursuitData.of(mob);
      data.putBoolean("zombie_pursuit.parkour_jumping", false);
      data.putBoolean("zombie_pursuit.parkour_downward_jump", false);
      data.remove("zombie_pursuit.parkour_jump_tick");
      data.remove("zombie_pursuit.parkour_jump_duration");
      data.remove("zombie_pursuit.parkour_start_x");
      data.remove("zombie_pursuit.parkour_start_y");
      data.remove("zombie_pursuit.parkour_start_z");
      data.remove("zombie_pursuit.parkour_target_x");
      data.remove("zombie_pursuit.parkour_target_y");
      data.remove("zombie_pursuit.parkour_target_z");
   }

   private static void finishJump(Mob mob) {
      stopJump(mob);
      mob.setDeltaMovement(0.0, 0.0, 0.0);
   }

   private static double horizontalDistance(double x1, double z1, double x2, double z2) {
      double dx = x2 - x1;
      double dz = z2 - z1;
      return Math.sqrt(dx * dx + dz * dz);
   }

   private static Vec3 getTargetDirection(Mob mob, LivingEntity target) {
      double x = target.getX() - mob.getX();
      double z = target.getZ() - mob.getZ();
      double length = Math.sqrt(x * x + z * z);
      return length < 0.001 ? null : new Vec3(x / length, 0.0, z / length);
   }
}
