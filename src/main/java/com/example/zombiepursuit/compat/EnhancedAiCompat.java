package com.example.zombiepursuit.compat;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;

public final class EnhancedAiCompat {
   private static final String MINE_TOWARDS_TARGET_GOAL = "insane96mcp.enhancedai.modules.mobs.miner.MineTowardsTargetGoal";

   private EnhancedAiCompat() {
   }

   public static void stopBlockBreaking(Mob mob) {
      GoalSelector goalSelector = mob.goalSelector;
      if (goalSelector != null) {
         goalSelector.getAvailableGoals().stream().filter(WrappedGoal::isRunning)
                .filter(EnhancedAiCompat::isBlockBreakingGoal).forEach(WrappedGoal::stop);
      }
   }

   private static boolean isBlockBreakingGoal(WrappedGoal wrappedGoal) {
      Goal goal = wrappedGoal.getGoal();
      return "insane96mcp.enhancedai.modules.mobs.miner.MineTowardsTargetGoal".equals(goal.getClass().getName());
   }
}
