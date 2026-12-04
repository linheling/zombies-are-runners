package com.example.zombiepursuit.mixin;

import com.example.zombiepursuit.ZombieSwim;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Zombie;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Eye position for the "human swimming" pose. The hitbox itself lives in {@link LivingEntityDimensionsMixin}
 * — {@code LivingEntity#getDimensions} is final in 1.21.1, so an Entity-targeted injection never runs.
 */
@Mixin({Entity.class})
public abstract class ZombieSwimEyeHeightMixin {
   @Inject(
      method = {"getEyeY"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void zombiesAreRunners$swimEyeY(CallbackInfoReturnable<Double> cir) {
      Entity self = (Entity)(Object) this;
      if (self instanceof Zombie zombie && ZombieSwim.shouldHumanSwim(zombie)) {
         cir.setReturnValue(zombie.getY() + 0.4);
      }
   }

   @Inject(
      method = {"getEyeHeight()F"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void zombiesAreRunners$swimEyeHeightNoArgs(CallbackInfoReturnable<Float> cir) {
      Entity self = (Entity)(Object) this;
      if (self instanceof Zombie zombie && ZombieSwim.shouldHumanSwim(zombie)) {
         cir.setReturnValue(0.4F);
      }
   }
}
