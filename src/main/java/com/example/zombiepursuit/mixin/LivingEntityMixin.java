package com.example.zombiepursuit.mixin;

import com.example.zombiepursuit.StructureProbe;
import com.example.zombiepursuit.ZombiePursuitTags;
import com.example.zombiepursuit.ZombiePursuitEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({LivingEntity.class})
public abstract class LivingEntityMixin {
   @Inject(
      method = {"hasLineOfSight"},
      at = {@At("RETURN")},
      cancellable = true
   )
   private void left4dead$seeThroughTransparentBlocks(Entity target, CallbackInfoReturnable<Boolean> cir) {
      if (!(Boolean)cir.getReturnValue()) {
         LivingEntity observer = (LivingEntity)(Object) this;
         if (observer instanceof Mob) {
            if (target instanceof Player player) {
               if (observer.level() == player.level()) {
                  if (observer instanceof Zombie zombie && ZombiePursuitEvents.isChasing(zombie)) {
                     if (hasLineOfSightThroughTransparentBlocks(observer, player)) {
                        cir.setReturnValue(true);
                     }

                     return;
                  }
               }
            }
         }
      }
   }

   private static boolean hasLineOfSightThroughTransparentBlocks(LivingEntity observer, Player player) {
      Vec3 start = observer.getEyePosition();
      Vec3 end = player.getEyePosition();
      Vec3 difference = end.subtract(start);
      double distance = difference.length();
      if (distance < 0.001) {
         return true;
      } else {
         Vec3 direction = difference.normalize();
         double step = 0.05;
         int steps = (int)Math.ceil(distance / step);
         BlockPos last = null;

         for (int i = 0; i <= steps; i++) {
            double travelled = Math.min((double)i * step, distance);
            Vec3 position = start.add(direction.scale(travelled));
            BlockPos pos = BlockPos.containing(position);
            // 0.05 sampling means twenty samples per block cell; without this the ray read the same block twenty
            // times, and every chasing zombie ran the ray again on its own next sight check.
            if (pos.equals(last)) {
               continue;
            }

            last = pos;
            // StructureProbe rather than level.getBlockState: the point of this whole override is to see through
            // glass and railings, and on a Sable ship the "opaque" side is a sub-level block the vanilla read
            // cannot see at all — so vanilla-only sampling concluded the opposite of what climbing and collision
            // concluded about the same block.
            BlockState state = StructureProbe.stateAt(observer.level(), pos);
            if (!state.isAir() && !isTransparentForMobVision(state)) {
               return false;
            }
         }

         return true;
      }
   }

   private static boolean isTransparentForMobVision(BlockState state) {
      return ZombiePursuitTags.isSeeThrough(state);
   }
}
