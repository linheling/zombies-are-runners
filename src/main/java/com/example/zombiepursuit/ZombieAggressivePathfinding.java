package com.example.zombiepursuit;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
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
   /** Progress sampling for {@link #hasLivePath}: 0.3 blocks of horizontal travel per 10 ticks keeps vanilla in charge. */
   private static final int ADVANCE_SAMPLE_TICKS = 10;
   private static final double ADVANCE_SQR = 0.09;
   private static final String ADV_CHECK_KEY = "zombie_pursuit.push_adv_check";
   private static final String ADV_UNTIL_KEY = "zombie_pursuit.push_adv_until";
   private static final String ADV_X_KEY = "zombie_pursuit.push_adv_x";
   private static final String ADV_Z_KEY = "zombie_pursuit.push_adv_z";

   private ZombieAggressivePathfinding() {
   }

   @SubscribeEvent
   public static void onZombieTick(EntityTickEvent.Post event) {
      if (event.getEntity() instanceof Zombie zombie) {
         if (!zombie.level().isClientSide() && zombie.isAlive() && ZombiePursuitEvents.isChasing(zombie)) {
            if ((Boolean)ZombiePursuitConfig.ENABLE_AGGRESSIVE_PATHFINDING.get()) {
               if (!ZombieLedgeGrab.isBusy(zombie) && !ZombieSickness.isFrozen(zombie)) {
                  if (!ZombieClimbing.isClimbing(zombie)) {
                     if (!ZombieSwim.shouldHumanSwim(zombie) && !ZombieParkour.isJumping(zombie) && !hasLivePath(zombie) && !FlowFieldSteering.isSteered(zombie)) {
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

   /**
    * True while the navigator holds a path that is still taking the zombie somewhere.
    *
    * <p>The obstacle probe only looks 1.5 blocks ahead in the straight target direction, so a zombie walking a
    * perfectly good detour alongside a glass wall or a fence line used to have that route cleared (and its facing
    * overwritten towards the wall) every {@link #STOP_INTERVAL} ticks — the route only counted if it happened to
    * lead away from the obstacle. Vanilla is left alone as long as it is actually delivering movement; the push
    * takes over when there is no path at all, when the pathfinder reports it stuck, or when the zombie stopped
    * advancing along a live path (a partial path ends at the wall it cannot pass, and the shortest possible
    * "not moving" window is what makes the climb / glass code start on time).</p>
    */
   private static boolean hasLivePath(Zombie zombie) {
      PathNavigation navigation = zombie.getNavigation();
      if (navigation.isDone() || navigation.isStuck()) {
         return false;
      }

      return isAdvancing(zombie);
   }

   private static boolean isAdvancing(Zombie zombie) {
      CompoundTag data = ZombiePursuitData.of(zombie);
      long now = zombie.level().getGameTime();
      if (now < data.getLong(ADV_CHECK_KEY)) {
         return now < data.getLong(ADV_UNTIL_KEY);
      }

      // First sample has no reference point yet, so "moved" is unknowable and counts as not advancing.
      boolean sampled = data.getLong(ADV_CHECK_KEY) != 0L;
      double dx = zombie.getX() - data.getDouble(ADV_X_KEY);
      double dz = zombie.getZ() - data.getDouble(ADV_Z_KEY);
      boolean advancing = sampled && dx * dx + dz * dz > ADVANCE_SQR;
      data.putLong(ADV_CHECK_KEY, now + ADVANCE_SAMPLE_TICKS);
      data.putDouble(ADV_X_KEY, zombie.getX());
      data.putDouble(ADV_Z_KEY, zombie.getZ());
      data.putLong(ADV_UNTIL_KEY, advancing ? now + ADVANCE_SAMPLE_TICKS : 0L);
      return advancing;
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
