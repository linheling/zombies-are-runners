package com.example.zombiepursuit;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Mob;

/**
 * "Scripted movement owns this zombie right now, keep the melee goal out of it."
 *
 * <p>Climbing, ledge grabbing, parkour and the detection pause all move the mob by hand. Clearing the navigation
 * every tick was the old way of keeping vanilla from steering it, but {@code PathNavigation.stop()} cannot stop
 * another goal from asking for a new path: the melee goal's {@code canContinueToUse} sees an empty navigator, ends,
 * and its {@code canUse} runs a fresh A* search on its next tick — so the stop both cost a search and achieved
 * nothing. This lock is checked in {@code MeleeAttackGoal.canUse} instead (see
 * {@code MeleeAttackGoalLockMixin}), which blocks the search before it happens.</p>
 *
 * <p>The owner re-asserts the lock every tick, so a lost or late release heals itself: it expires after a few
 * ticks at most.</p>
 */
public final class ZombieActionLock {
   private static final String UNTIL_KEY = "zombie_pursuit.move_lock_until";

   private ZombieActionLock() {
   }

   /** Keeps the melee goal away for {@code ticks} ticks, counted from now. */
   public static void lock(Mob mob, int ticks) {
      ZombiePursuitData.of(mob).putLong(UNTIL_KEY, mob.level().getGameTime() + (long)ticks);
   }

   public static boolean isLocked(Mob mob) {
      CompoundTag data = ZombiePursuitData.of(mob);
      return data.contains(UNTIL_KEY) && mob.level().getGameTime() < data.getLong(UNTIL_KEY);
   }

   /** Called when the action ends so the melee goal can start on the very next tick. */
   public static void release(Mob mob) {
      ZombiePursuitData.of(mob).remove(UNTIL_KEY);
   }
}
