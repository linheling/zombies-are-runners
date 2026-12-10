package com.example.zombiepursuit.mixin;

import com.example.zombiepursuit.ZombieMemory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({TargetGoal.class})
public abstract class TargetGoalMemoryMixin {
   @Shadow
   @Final
   protected Mob mob;
   @Shadow
   protected LivingEntity targetMob;

   @Inject(
      method = {"canContinueToUse"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void zombiesAreRunners$longMemory(CallbackInfoReturnable<Boolean> cir) {
      LivingEntity target = this.mob.getTarget();
      if (target == null) {
         target = this.targetMob;
      }

      if (ZombieMemory.shouldKeepTarget(this.mob, target)) {
         // NeoForge fires LivingChangeTargetEvent from Mob#setTarget unconditionally — same target or not — and this
         // runs on every canContinueToUse check, so re-asserting an unchanged target is a per tick event for no
         // state change.
         if (this.mob.getTarget() != target) {
            this.mob.setTarget(target);
         }
         cir.setReturnValue(true);
      }
   }
}
