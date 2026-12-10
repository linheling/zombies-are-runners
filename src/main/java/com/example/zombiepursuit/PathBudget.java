package com.example.zombiepursuit;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Zombie;

/**
 * Shrinks the pathfinder's node budget for a zombie that is chasing but not getting anywhere.
 *
 * <p>{@code PathNavigation} bakes {@code maxVisitedNodes = floor(FOLLOW_RANGE * 16)} — 560 for a zombie — into its
 * {@code PathFinder} once, at construction, and multiplies it per search by a public multiplier. Measured in
 * HANDOVER §4.12 on the "target on an unreachable pillar" scenario, dropping that multiplier to 0.686 (560 → 384
 * nodes) cuts block queries per search by 5.9% and tick CPU by 7.4%, without touching any gameplay setting —
 * unlike lowering {@code FOLLOW_RANGE}, which would also shorten the 64 block hunting memory this mod is built
 * around.</p>
 *
 * <p><b>Why the trigger is movement, not path quality.</b> The obvious signal is {@link Path#canReach()}, and a
 * probe on a purpose-built arena showed why it is the wrong one: of twelve zombies chasing a player on top of a
 * five block pillar, eight had <em>no path at all</em> ({@code createPath} returned {@code null}) and none had a
 * partial path, so a {@code canReach()} trigger would have fired zero times. The other trap is that a search
 * truncated by the budget also reports {@code canReach() == false}, so keying on it would shrink the budget of a
 * zombie that simply has a long way to go — making the next truncation more likely. Distance travelled per tick
 * has neither problem: it is the ground truth for "stuck", and a zombie making progress is never touched.</p>
 *
 * <p>Scripted movement phases are excluded, because standing still is correct while climbing, grabbing a ledge,
 * jumping a gap, lying down sick or squeezed prone.</p>
 */
public final class PathBudget {
   /** Squared distance per sample that counts as "closer to the target" (0.1 blocks). */
   private static final double CLOSING_SQR = 0.01;
   /** How often the position is compared; one sample per this many ticks. */
   private static final int SAMPLE_TICKS = 4;

   /** Per-zombie stall bookkeeping. Weak keys: a dead zombie's entry disappears with the entity. */
   private static final Map<Zombie, State> STATES = new WeakHashMap<>();

   private static final class State {
      double lastDistSqr = -1.0;
      long nextSample;
      int stillTicks;
      boolean engaged;
   }

   private PathBudget() {
   }

   /** Called once per tick while the zombie is chasing. Two field reads unless the sample is due. */
   static void update(Zombie zombie) {
      if (!(Boolean)ZombiePursuitConfig.ENABLE_PATH_BUDGET.get()) {
         if (STATES.containsKey(zombie)) {
            release(zombie);
         }

         return;
      }

      LivingEntity target = zombie.getTarget();
      if (target == null) {
         if (STATES.containsKey(zombie)) {
            release(zombie);
         }

         return;
      }

      long now = zombie.level().getGameTime();
      State state = STATES.computeIfAbsent(zombie, z -> new State());
      if (now < state.nextSample) {
         return;
      }

      state.nextSample = now + SAMPLE_TICKS;
      PathNavigation navigation = zombie.getNavigation();
      double distSqr = zombie.distanceToSqr(target);

      // Ground truth: is the zombie getting closer? Jostling in a crowd changes position without closing the gap,
      // and a long-but-walkable path closes it, so neither is mistaken for being stuck.
      boolean closing = state.lastDistSqr >= 0.0 && distSqr < state.lastDistSqr - CLOSING_SQR;
      state.lastDistSqr = distSqr;

      if (closing || isScriptedMovement(zombie)) {
         state.stillTicks = 0;
         if (state.engaged) {
            navigation.resetMaxVisitedNodesMultiplier();
            state.engaged = false;
            note("release", zombie, state);
         }

         return;
      }

      state.stillTicks += SAMPLE_TICKS;
      int threshold = (Integer)ZombiePursuitConfig.PATH_BUDGET_STALL_TICKS.get();
      if (!state.engaged && state.stillTicks >= threshold) {
         navigation.setMaxVisitedNodesMultiplier((float)(double)(Double)ZombiePursuitConfig.PATH_BUDGET_MULTIPLIER.get());
         state.engaged = true;
         note("engage", zombie, state);
      }
   }

   /** True while something other than pathfinding is supposed to be moving (or holding) the zombie. */
   private static boolean isScriptedMovement(Zombie zombie) {
      return ZombieClimbing.isClimbing(zombie)
         || ZombieLedgeGrab.isBusy(zombie)
         || ZombieParkour.isJumping(zombie)
         || HuskCrawl.isLow(zombie)
         || ZombieSickness.isFrozen(zombie)
         || ZombieSwim.shouldHumanSwim(zombie);
   }

   /** Drops the bookkeeping and hands the full budget back. Safe to call on any zombie, in any state. */
   static void release(Zombie zombie) {
      State state = STATES.remove(zombie);
      if (state != null && state.engaged) {
         zombie.getNavigation().resetMaxVisitedNodesMultiplier();
         note("release", zombie, state);
      }
   }

   private static void note(String what, Zombie zombie, State state) {
      if ((Boolean)ZombiePursuitConfig.DEBUG_PATH_BUDGET.get()) {
         BlockPos where = zombie.blockPosition();
         ZombiePursuitMod.LOG.info(
            "[pathbudget] {} zombie={} still={}t at {} multiplier={}",
            what, zombie.getId(), state.stillTicks, where.toShortString(),
            state.engaged ? ZombiePursuitConfig.PATH_BUDGET_MULTIPLIER.get() : 1.0
         );
      }
   }
}
