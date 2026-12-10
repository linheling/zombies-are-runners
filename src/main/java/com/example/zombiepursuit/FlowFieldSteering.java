package com.example.zombiepursuit;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;

/**
 * Drives a chasing zombie from the shared {@link FlowField} instead of from its own A* search.
 *
 * <p>Three rules keep this from breaking the rest of the mod:</p>
 *
 * <ul>
 *   <li><b>Hand back before melee range.</b> Inside {@link #FIELD_RANGE} the vanilla melee goal takes over again:
 *       it is cheap at that distance, and it is also what actually deals the damage — this mod only plays the
 *       swing animation ({@code ZombiePursuitEvents.tryMeleeSwing}). Steering right up to the player would leave
 *       zombies swinging for nothing.</li>
 *   <li><b>Lock, do not clear.</b> {@code ZombieActionLock} keeps {@code MeleeAttackGoal.canUse} from spending an
 *       A* on a zombie this layer is driving. The navigation is stopped once, when a route is taken, not every
 *       tick.</li>
 *   <li><b>Refuse rather than guess.</b> No field, no route, a route that is not legal for this zombie's own
 *       direction, or a scripted movement phase taking over all mean the same thing: drop the route and let the
 *       existing pathing code run. Every refusal is counted, so the fallback rate is measurable.</li>
 * </ul>
 */
public final class FlowFieldSteering {
   /** Longest parent chain followed per route; a 32 block radius never needs more. */
   private static final int MAX_STEPS = 48;
   /** Closer than this the melee goal is both cheaper and required (it owns the damage). */
   private static final double FIELD_RANGE = 4.0;
   private static final double FIELD_RANGE_SQR = FIELD_RANGE * FIELD_RANGE;
   private static final double REACHED_SQR = 0.64;
   private static final float SPEED = 1.3F;

   /** Cached parent chains. Keyed by entity identity and weakly held, so a dead zombie costs nothing. */
   private static final Map<Zombie, Route> ROUTES = new WeakHashMap<>();

   private static final class Route {
      final List<BlockPos> steps;
      final long expires;
      int index;

      Route(List<BlockPos> steps, long expires) {
         this.steps = steps;
         this.expires = expires;
      }
   }

   private FlowFieldSteering() {
   }

   /** True while this zombie is being driven by this layer (used to switch the aggressive push off). */
   static boolean isSteered(Zombie zombie) {
      return ROUTES.containsKey(zombie);
   }

   /** Drops the cached route. The action lock expires on its own, so climbing and parkour keep their lease. */
   static void release(Zombie zombie) {
      ROUTES.remove(zombie);
   }

   static boolean steer(Zombie zombie) {
      if (!(Boolean)ZombiePursuitConfig.ENABLE_FLOW_FIELD.get()) {
         return false;
      }

      if (!(zombie.level() instanceof ServerLevel level)) {
         return false;
      }

      LivingEntity target = zombie.getTarget();
      if (!(target instanceof Player player) || !player.isAlive() || player.isSpectator() || player.isCreative()) {
         ROUTES.remove(zombie);
         return false;
      }

      if (zombie.distanceToSqr(player) < FIELD_RANGE_SQR) {
         ROUTES.remove(zombie);
         return false;
      }

      // Scripted movement owns the zombie during these phases; fighting them is how the turning-in-place problem
      // was introduced in the first place.
      if (ZombieClimbing.isClimbing(zombie)
         || ZombieLedgeGrab.isBusy(zombie)
         || ZombieParkour.isJumping(zombie)
         || HuskCrawl.isLow(zombie)
         || ZombieSqueeze.isDuck(zombie)
         || ZombieSickness.isFrozen(zombie)) {
         ROUTES.remove(zombie);
         return false;
      }

      long now = level.getGameTime();
      FlowField field = FlowFieldService.get(level, player, zombie);
      if (field == null) {
         ROUTES.remove(zombie);
         FlowFieldService.noteFallback();
         return false;
      }

      Route route = ROUTES.get(zombie);
      if (route == null || now >= route.expires || route.index >= route.steps.size()) {
         BlockPos from = new BlockPos(zombie.getBlockX(), Mth.floor(zombie.getY() + 0.5), zombie.getBlockZ());
         List<BlockPos> steps = field.route(from, MAX_STEPS);
         if (steps == null || steps.isEmpty() || !field.validate(zombie, steps)) {
            ROUTES.remove(zombie);
            FlowFieldService.noteFallback();
            return false;
         }

         // Once, on acquisition: an empty navigation ends any running melee goal, and the lock then keeps it from
         // starting another search. Clearing it every tick would pay a search it cannot prevent.
         zombie.getNavigation().stop();
         route = new Route(steps, now + (Integer)ZombiePursuitConfig.FLOW_FIELD_RESCAN_TICKS.get());
         ROUTES.put(zombie, route);
      }

      BlockPos next = null;
      while (route.index < route.steps.size()) {
         BlockPos step = route.steps.get(route.index);
         double dx = (double)step.getX() + 0.5 - zombie.getX();
         double dz = (double)step.getZ() + 0.5 - zombie.getZ();
         if (dx * dx + dz * dz < REACHED_SQR && Math.abs((double)step.getY() - zombie.getY()) < 1.5) {
            route.index++;
            continue;
         }

         next = step;
         break;
      }

      if (next == null) {
         ROUTES.remove(zombie);
         return false;
      }

      double tx = (double)next.getX() + 0.5;
      double ty = next.getY();
      double tz = (double)next.getZ() + 0.5;
      ZombieActionLock.lock(zombie, 3);
      zombie.getMoveControl().setWantedPosition(tx, ty, tz, SPEED);
      float yaw = (float)(Math.atan2(-(tx - zombie.getX()), tz - zombie.getZ()) * 180.0 / Math.PI);
      zombie.setYRot(yaw);
      zombie.yBodyRot = yaw;
      FlowFieldService.noteSteer();
      return true;
   }
}
