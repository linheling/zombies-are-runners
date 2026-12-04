package com.example.zombiepursuit.mixin;

import com.example.zombiepursuit.ZombiePursuitConfig;
import net.minecraft.world.entity.monster.Zombie;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({Zombie.class})
public abstract class ZombieDrownedConversionMixin {
   @Inject(
      method = {"doUnderWaterConversion"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void zombiesAreRunners$noDrownedConversion(CallbackInfo ci) {
      if ((Boolean)ZombiePursuitConfig.ENABLE_HUMAN_SWIMMING.get()) {
         ci.cancel();
      }
   }
}
