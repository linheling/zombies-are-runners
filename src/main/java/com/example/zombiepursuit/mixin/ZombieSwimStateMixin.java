package com.example.zombiepursuit.mixin;

import com.example.zombiepursuit.ZombieSwim;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({LivingEntity.class})
public abstract class ZombieSwimStateMixin {
   @Inject(
      method = {"isVisuallySwimming"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void zombiesAreRunners$forceVisuallySwimming(CallbackInfoReturnable<Boolean> cir) {
      LivingEntity self = (LivingEntity)(Object) this;
      if (self instanceof Zombie zombie && ZombieSwim.shouldHumanSwim(zombie)) {
         cir.setReturnValue(true);
      }
   }

   @Inject(
      method = {"getSwimAmount"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void zombiesAreRunners$forceSwimAmount(float partialTick, CallbackInfoReturnable<Float> cir) {
      LivingEntity self = (LivingEntity)(Object) this;
      if (self instanceof Zombie zombie && ZombieSwim.shouldHumanSwim(zombie)) {
         cir.setReturnValue(1.0F);
      }
   }
}
