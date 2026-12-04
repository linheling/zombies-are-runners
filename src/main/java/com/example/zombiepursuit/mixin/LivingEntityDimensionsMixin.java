package com.example.zombiepursuit.mixin;

import com.example.zombiepursuit.HuskCrawl;
import com.example.zombiepursuit.ZombieSickness;
import com.example.zombiepursuit.ZombieSqueeze;
import com.example.zombiepursuit.ZombieSwim;

import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.monster.Zombie;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hitbox overrides for every zombie pose the mod uses, in one priority chain.
 *
 * <p>These used to live on {@code @Mixin(Entity.class)}, which silently did nothing: 1.21.1 declares
 * {@code LivingEntity#getDimensions(Pose)} as {@code final} and it overrides {@code Entity}'s version, so the
 * Entity injection was never reached for any living entity — the husk crawl box included. Targeting
 * {@code LivingEntity} directly is what makes the shrink actually happen (a final method can still be
 * injected, it just cannot be overridden).</p>
 *
 * <p>Priority, smallest box first, so the tightest pose wins when several conditions overlap:</p>
 * <ol>
 *   <li>prone ({@link ZombieSqueeze#isProne}) — 0.6 × 0.5</li>
 *   <li>crawl ({@link HuskCrawl#isLow}, includes husk crawl and low-gap crawl) — 0.6 × 1.0</li>
 *   <li>duck ({@link ZombieSqueeze#isDuck}) — 0.6 × 1.5</li>
 *   <li>lying sick ({@link ZombieSickness#isLow}) — body sized</li>
 *   <li>human swimming ({@link ZombieSwim#isHumanSwimmer}) — 0.6 × 0.6</li>
 * </ol>
 */
@Mixin({LivingEntity.class})
public abstract class LivingEntityDimensionsMixin {
   @Inject(
      method = {"getDimensions"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void zombiesAreRunners$dimensions(Pose pose, CallbackInfoReturnable<EntityDimensions> cir) {
      LivingEntity self = (LivingEntity)(Object) this;
      if (!(self instanceof Zombie zombie)) {
         return;
      }

      if (ZombieSqueeze.isProne(zombie)) {
         cir.setReturnValue(EntityDimensions.scalable(0.6F, 0.5F));
         return;
      }

      if (HuskCrawl.isLow(zombie)) {
         cir.setReturnValue(EntityDimensions.scalable(HuskCrawl.LOW_WIDTH, HuskCrawl.LOW_HEIGHT));
         return;
      }

      if (ZombieSqueeze.isDuck(zombie)) {
         cir.setReturnValue(EntityDimensions.scalable(0.6F, 1.5F));
         return;
      }

      if (ZombieSickness.isLow(zombie)) {
         cir.setReturnValue(EntityDimensions.scalable(ZombieSickness.bodyWidth(zombie), ZombieSickness.bodyHeight(zombie)));
         return;
      }

      if (ZombieSwim.isHumanSwimmer(zombie) && (pose == Pose.SWIMMING || ZombieSwim.shouldHumanSwim(zombie))) {
         cir.setReturnValue(EntityDimensions.scalable(0.6F, 0.6F));
      }
   }
}
