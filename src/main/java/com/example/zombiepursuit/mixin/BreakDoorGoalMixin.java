package com.example.zombiepursuit.mixin;

import com.example.zombiepursuit.ZombiePursuitConfig;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.ai.goal.BreakDoorGoal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({BreakDoorGoal.class})
public abstract class BreakDoorGoalMixin {
   @Inject(
      method = {"isValidDifficulty"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void zombiesAreRunners$anyDifficulty(Difficulty difficulty, CallbackInfoReturnable<Boolean> cir) {
      if ((Boolean)ZombiePursuitConfig.ENABLE_DOOR_BREAKING.get()) {
         cir.setReturnValue(true);
      }
   }
}
