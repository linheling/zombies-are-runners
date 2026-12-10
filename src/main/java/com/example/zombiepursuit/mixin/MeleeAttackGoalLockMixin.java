package com.example.zombiepursuit.mixin;

import com.example.zombiepursuit.ZombieActionLock;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps the vanilla melee goal from pathing a zombie that scripted movement is currently driving.
 *
 * <p>{@code MeleeAttackGoal.canUse} is where the A* search actually happens ({@code createPath} right before the
 * return), so refusing here is the only place that can prevent the search rather than undo it afterwards. The old
 * approach — calling {@code PathNavigation.stop()} every tick from the climbing / ledge / parkour / detection-pause
 * code — could not prevent it: an empty navigator just makes {@code canContinueToUse} false, the goal ends, and the
 * next {@code canUse} searches again.</p>
 */
@Mixin({MeleeAttackGoal.class})
public abstract class MeleeAttackGoalLockMixin {
   @Shadow
   @Final
   protected PathfinderMob mob;

   @Inject(
      method = {"canUse"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void zombiesAreRunners$respectActionLock(CallbackInfoReturnable<Boolean> cir) {
      if (ZombieActionLock.isLocked(this.mob)) {
         cir.setReturnValue(false);
      }
   }
}
