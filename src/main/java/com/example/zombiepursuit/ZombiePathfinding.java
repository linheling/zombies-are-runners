package com.example.zombiepursuit;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.pathfinder.Path;

/**
 * The single gate every mod-side path request goes through.
 *
 * <p>Vanilla separates two questions the old code answered with one: "do I want a path" and "may I search now".
 * {@code PathNavigation.isDone()} only answers the first — it is true both when there is no path at all and when
 * the last node was just walked, so {@code if (isDone()) moveTo(...)} re-searches as fast as the mob can walk the
 * old path away. And a failed search is not {@code null} either: {@code PathFinder} hands back a partial path with
 * {@code canReach() == false}, which walks out in a few ticks and loops. Asking again every tick is exactly what
 * turns one unreachable target into a permanent A* stream.</p>
 *
 * <p>Callers ask {@link #claimAttempt} before searching and report the outcome with {@link #noteResult}. The next
 * attempt is at least {@code intervalTicks} away, an empty or unreachable result pushes it out further, and the
 * per-entity jitter keeps a batch of zombies spawned on the same tick from all searching on the same tick.</p>
 */
final class ZombiePathfinding {
   private static final String NEXT_TRY_KEY = "zombie_pursuit.path_next_try";
   private static final String FAIL_UNTIL_KEY = "zombie_pursuit.path_fail_until";

   private ZombiePathfinding() {
   }

   /** True when this mob may run one search now; also books the earliest time for the next one. */
   static boolean claimAttempt(Mob mob, int intervalTicks) {
      CompoundTag data = ZombiePursuitData.of(mob);
      long now = mob.level().getGameTime();
      if (now < data.getLong(NEXT_TRY_KEY) || now < data.getLong(FAIL_UNTIL_KEY)) {
         return false;
      }

      data.putLong(NEXT_TRY_KEY, now + (long)intervalTicks + (long)jitter(mob, intervalTicks));
      return true;
   }

   /**
    * Records how a search went. Empty and unreachable results (the usual shape of "target is walled in") start a
    * backoff so the mob walks off along whatever it has instead of re-searching immediately.
    *
    * @return true when the path actually reaches the target
    */
   static boolean noteResult(Mob mob, Path path, int failBackoffTicks) {
      if (path != null && path.canReach()) {
         return true;
      }

      noteFailure(mob, failBackoffTicks);
      return false;
   }

   static void noteFailure(Mob mob, int failBackoffTicks) {
      CompoundTag data = ZombiePursuitData.of(mob);
      data.putLong(FAIL_UNTIL_KEY, mob.level().getGameTime() + (long)failBackoffTicks + (long)jitter(mob, failBackoffTicks / 2 + 1));
   }

   /** Drops the bookkeeping, e.g. when the mob gets a real path from somewhere else. */
   static void clear(Mob mob) {
      CompoundTag data = ZombiePursuitData.of(mob);
      data.remove(NEXT_TRY_KEY);
      data.remove(FAIL_UNTIL_KEY);
   }

   /** Deterministic per-entity offset: stable for the entity's lifetime, distinct across a spawned batch. */
   private static int jitter(Mob mob, int range) {
      if (range <= 1) {
         return 0;
      }

      return Math.floorMod(mob.getId() * 31 + mob.tickCount / 20, range);
   }
}
