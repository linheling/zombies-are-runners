package com.example.zombiepursuit;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

final class ClimbShared {
   private ClimbShared() {
   }

   static boolean isClimbable(BlockState state) {
      return ZombiePursuitTags.isClimbable(state);
   }

   /**
    * Height of the climbable block's actual collision top (fence post 1.5, bars 1.0, ladder 1.0 by fallback),
    * measured from the shape instead of the old hardcoded "bars ? 1.0 : 1.5".
    */
   static double collisionTop(Level level, BlockPos pos) {
      double top = StructureProbe.surfaceY(level, pos) - pos.getY();
      return top <= 0.0 ? 1.0 : top;
   }

   static boolean isSolidStep(Level level, BlockPos pos) {
      return !isClimbable(StructureProbe.stateAt(level, pos))
              && !StructureProbe.hasFluidAt(level, pos)
              && StructureProbe.solidAt(level, pos);
   }

   static boolean canOccupyAt(Mob mob, double x, double y, double z) {
      AABB box = mob.getBoundingBox().move(x - mob.getX(), y - mob.getY(), z - mob.getZ());
      return StructureProbe.canOccupy(mob, box);
   }

   static boolean isFree(Level level, BlockPos pos) {
      return !StructureProbe.solidAt(level, pos) && !StructureProbe.hasFluidAt(level, pos);
   }

   static float yawOf(double dx, double dz) {
      return (float)(Math.atan2(-dx, dz) * (180.0 / Math.PI));
   }

   /**
    * How long (ticks) the facing written by {@link #faceYaw} outranks other systems.
    *
    * <p>Several systems steer a zombie's yaw every tick: the climb / ledge-grab / reach code turns it towards the
    * thing it is about to grab, while {@code ZombieAggressivePathfinding} snaps it towards the target. When both
    * fire on the same tick and disagree (typical on a ship deck: a railing on one side, the target on the other)
    * the yaw flips back and forth every tick and the zombie visibly spins on the spot. Whoever called
    * {@code faceYaw} most recently owns the facing for a few ticks, and the pathfinding push defers.</p>
    */
   private static final int FACING_LOCK_TICKS = 4;
   private static final java.util.Map<Mob, Long> FACING_LOCK =
      java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

   static void faceYaw(Mob mob, float yaw, float maxStep) {
      float diff = Mth.wrapDegrees(yaw - mob.getYRot());
      float next = mob.getYRot() + Mth.clamp(diff, -maxStep, maxStep);
      mob.setYRot(next);
      mob.setYBodyRot(next);
      mob.setYHeadRot(next);
      lockFacing(mob);
   }

   static void lockFacing(Mob mob) {
      FACING_LOCK.put(mob, mob.level().getGameTime() + FACING_LOCK_TICKS);
   }

   /** True while a climb / ledge / reach / pose owns the facing; other systems must not override yaw. */
   static boolean isFacingLocked(Mob mob) {
      Long until = FACING_LOCK.get(mob);
      return until != null && mob.level().getGameTime() <= until;
   }

   static double personality(Mob mob) {
      return (double)(mob.getUUID().hashCode() >>> 3 & 1023) / 1023.0;
   }

   static void freeze(Mob mob) {
      mob.getNavigation().stop();
      hold(mob);
   }

   /**
    * Keeps a scripted mob from drifting without touching the navigation.
    *
    * <p>{@code PathNavigation.stop()} used to be called every tick during climbing, ledge grabbing and parkour to
    * keep vanilla from steering the mob away — but an empty navigator makes the melee goal end and re-search, so
    * the sustained phases were paying one A* per search interval to achieve nothing. The sustained phases now lock
    * the melee goal out ({@link ZombieActionLock}) and only dampen the movement here.</p>
    */
   static void hold(Mob mob) {
      mob.getMoveControl().setWantedPosition(mob.getX(), mob.getY(), mob.getZ(), 0.0);
      mob.setSpeed(0.0F);
   }

   static boolean climbableAhead(Mob mob, double dx, double dz) {
      double len = Math.sqrt(dx * dx + dz * dz);
      if (len < 0.001) {
         return false;
      } else {
         double nx = dx / len;
         double nz = dz / len;

         for (double distance = 0.35; distance <= 1.25; distance += 0.15) {
            BlockPos feet = BlockPos.containing(mob.getX() + nx * distance, mob.getY() + 0.05, mob.getZ() + nz * distance);
            if (isClimbable(StructureProbe.stateAt(mob.level(), feet))
                  || isClimbable(StructureProbe.stateAt(mob.level(), feet.above()))) {
               return true;
            }
         }

         return false;
      }
   }
}
