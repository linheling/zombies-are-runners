package com.example.zombiepursuit.mixin;

import com.example.zombiepursuit.ZombieSickness;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Zombie;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Eye height for the "sick zombie lying down" pose. The hitbox itself lives in
 * {@link LivingEntityDimensionsMixin} — {@code LivingEntity#getDimensions} is final in 1.21.1, so an
 * Entity-targeted injection never runs.
 */
@Mixin({Entity.class})
public abstract class SickLieMixin {
   @Inject(
      method = {"getEyeY"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void zombiesAreRunners$lieEyeY(CallbackInfoReturnable<Double> cir) {
      Entity self = (Entity)(Object) this;
      if (self instanceof Zombie zombie && ZombieSickness.hasEyeOverride(zombie)) {
         cir.setReturnValue(zombie.getY() + (double)ZombieSickness.bodyEye(zombie));
      }
   }

   @Inject(
      method = {"getEyeHeight()F"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void zombiesAreRunners$lieEyeHeight(CallbackInfoReturnable<Float> cir) {
      Entity self = (Entity)(Object) this;
      if (self instanceof Zombie zombie && ZombieSickness.hasEyeOverride(zombie)) {
         cir.setReturnValue(ZombieSickness.bodyEye(zombie));
      }
   }
}
