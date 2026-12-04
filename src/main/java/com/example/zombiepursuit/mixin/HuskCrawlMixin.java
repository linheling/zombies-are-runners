package com.example.zombiepursuit.mixin;

import com.example.zombiepursuit.ZombieSqueeze;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Zombie;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Eye height while squeezed / crawling. The hitbox itself lives in {@link LivingEntityDimensionsMixin} —
 * {@code LivingEntity#getDimensions} is final in 1.21.1, so an Entity-targeted injection never runs.
 */
@Mixin({Entity.class})
public abstract class HuskCrawlMixin {
   @Inject(
      method = {"getEyeY"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void zombiesAreRunners$huskCrawlEyeY(CallbackInfoReturnable<Double> cir) {
      Entity self = (Entity)(Object) this;
      if (self instanceof Zombie zombie && ZombieSqueeze.isSqueezed(zombie)) {
         cir.setReturnValue(zombie.getY() + (double)ZombieSqueeze.eyeHeight(zombie));
      }
   }

   @Inject(
      method = {"getEyeHeight()F"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void zombiesAreRunners$huskCrawlEyeHeight(CallbackInfoReturnable<Float> cir) {
      Entity self = (Entity)(Object) this;
      if (self instanceof Zombie zombie && ZombieSqueeze.isSqueezed(zombie)) {
         cir.setReturnValue(ZombieSqueeze.eyeHeight(zombie));
      }
   }
}
