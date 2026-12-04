package com.example.zombiepursuit;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "zombies_are_runners",
   bus = EventBusSubscriber.Bus.GAME
)
public final class ZombieAggressivePathfinding {
   private static final double CHECK_DISTANCE = 1.5;
   private static final double MOVE_SPEED = 0.36;
   /** Ticks between two forced navigation stops for one zombie. */
   private static final int STOP_INTERVAL = 10;
   private static final String STOP_UNTIL_KEY = "zombie_pursuit.aggressive_stop_until";

   private ZombieAggressivePathfinding() {
   }

   @SubscribeEvent
   public static void onZombieTick(EntityTickEvent.Post event) {
      if (event.getEntity() instanceof Zombie zombie) {
         if (!zombie.level().isClientSide() && zombie.isAlive() && ZombiePursuitEvents.isChasing(zombie)) {
            if ((Boolean)ZombiePursuitConfig.ENABLE_AGGRESSIVE_PATHFINDING.get()) {
               if (!ZombieLedgeGrab.isBusy(zombie) && !ZombieSickness.isFrozen(zombie)) {
                  if (!ZombieClimbing.isClimbing(zombie)) {
                     if (!ZombieSwim.shouldHumanSwim(zombie)) {
                        LivingEntity target = zombie.getTarget();
                        if (target != null && target.isAlive()) {
                           Vec3 direction = getTargetDirection(zombie, target);
                           if (direction != null) {
                              BlockPos obstacle = findObstacle(zombie, direction);
                              if (obstacle != null) {
                                 BlockState obstacleState = StructureProbe.stateAt(zombie.level(), obstacle);
                                 if (!isClimbableBlock(obstacleState) || !ZombieClimbing.isClimbingTemporarilyDisabled(zombie)) {
                                    push(zombie, direction);
                                 }
                              }
                              else if (HuskCrawl.isUnderLowCeiling(zombie)) {
                                 // Crawling through a low tunnel: vanilla pathfinding gives up here, so keep
                                 // pressing forward until the zombie is out the other side.
                                 push(zombie, direction);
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

   private static BlockPos findObstacle(Zombie zombie, Vec3 direction) {
      for (double distance = 0.35; distance <= 1.5; distance += 0.15) {
         double x = zombie.getX() + direction.x * distance;
         double z = zombie.getZ() + direction.z * distance;
         int minY = (int)Math.floor(zombie.getBoundingBox().minY);
         int maxY = (int)Math.floor(zombie.getBoundingBox().maxY);

         for (int y = minY; y <= maxY; y++) {
            BlockPos pos = BlockPos.containing(x, (double)y, z);
            BlockState state = StructureProbe.stateAt(zombie.level(), pos);
            if (isSpecialObstacle(state)) {
               return pos;
            }
         }
      }

      return null;
   }

   private static boolean isSpecialObstacle(BlockState state) {
      return isClimbableBlock(state) || ZombiePursuitTags.isGlass(state);
   }

   private static boolean isClimbableBlock(BlockState state) {
      return ClimbShared.isClimbable(state);
   }

   private static Vec3 getTargetDirection(Zombie zombie, LivingEntity target) {
      double x = target.getX() - zombie.getX();
      double z = target.getZ() - zombie.getZ();
      double length = Math.sqrt(x * x + z * z);
      return length < 0.001 ? null : new Vec3(x / length, 0.0, z / length);
   }

   private static void push(Zombie zombie, Vec3 direction) {
      maybeStopNavigation(zombie);
      zombie.setDeltaMovement(direction.x * 0.36, zombie.getDeltaMovement().y, direction.z * 0.36);
      // Never fight another system for the facing: snapping 180 degrees every tick while the climb / ledge /
      // reach code turns the other way is what made zombies spin on the spot.
      if (ClimbShared.isFacingLocked(zombie) || ZombieParkour.isJumping(zombie)) {
         return;
      }
      zombie.setYRot((float)(Math.atan2(-direction.x, direction.z) * 180.0 / Math.PI));
      zombie.setYBodyRot(zombie.getYRot());
      zombie.setYHeadRot(zombie.getYRot());
   }

   /**
    * Stops the navigation at most once every {@link #STOP_INTERVAL} ticks per zombie.
    *
    * <p>{@code PathNavigation.stop()} drops the current path, which makes {@code MeleeAttackGoal} end and restart
    * on the next tick — and every restart runs a full A* search. With an unreachable target (a player on a pillar
    * or behind a wall) that search explores its whole node budget and finds nothing, so stopping every tick turned
    * a herd of locked-on zombies into one full path search per zombie per tick: that was the MSPT spike. Between
    * stops the vanilla goal keeps its own recalculation cadence, and the per tick speed push above is unaffected.</p>
    */
   private static void maybeStopNavigation(Zombie zombie) {
      CompoundTag data = ZombiePursuitData.of(zombie);
      long now = zombie.level().getGameTime();
      if (now < data.getLong(STOP_UNTIL_KEY)) {
         return;
      }
      // Per entity jitter so a herd does not all stop (and therefore all repath) on the same tick.
      data.putLong(STOP_UNTIL_KEY, now + STOP_INTERVAL + (zombie.getId() & 3));
      zombie.getNavigation().stop();
   }
}
