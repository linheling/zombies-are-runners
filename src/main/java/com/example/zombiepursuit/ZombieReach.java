package com.example.zombiepursuit;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "zombies_are_runners",
   bus = EventBusSubscriber.Bus.GAME
)
public final class ZombieReach {
   private static final String REACH_TICKS = "zombie_pursuit.reach_ticks";
   private static final int RAMP = 8;
   private static final double TARGET_RANGE_SQR = 36.0;

   private ZombieReach() {
   }

   @SubscribeEvent
   public static void onTick(EntityTickEvent.Post event) {
      if (event.getEntity() instanceof Zombie zombie && !zombie.level().isClientSide()) {
         int ticks = ZombiePursuitData.of(zombie).getInt("zombie_pursuit.reach_ticks");
         boolean reaching = zombie.isAlive() && (Boolean)ZombiePursuitConfig.ENABLE_MOD.get() && wantsToReach(zombie);
         if (reaching) {
            ticks = Math.min(8, ticks + 1);
            ZombiePursuitData.of(zombie).putInt("zombie_pursuit.reach_ticks", ticks);
            ClimbAnim.set(zombie, 8, (float)ticks / 8.0F);
         } else if (ticks > 0) {
            if (--ticks > 0) {
               ZombiePursuitData.of(zombie).putInt("zombie_pursuit.reach_ticks", ticks);
               if (ClimbAnim.state(zombie) == 8) {
                  ClimbAnim.set(zombie, 8, (float)ticks / 8.0F);
               }
            } else {
               ZombiePursuitData.of(zombie).remove("zombie_pursuit.reach_ticks");
               if (ClimbAnim.state(zombie) == 8) {
                  ClimbAnim.set(zombie, 0, 0.0F);
               }
            }
         }

         return;
      }
   }

   private static boolean wantsToReach(Zombie zombie) {
      if (ZombiePursuitEvents.isChasing(zombie)
         && !ZombieClimbing.isClimbing(zombie)
         && !ZombieLedgeGrab.isBusy(zombie)
         && !ZombieParkour.isJumping(zombie)
         && !ClimbAnim.isRecovering(zombie)
         && !zombie.isOnFire()
         && !zombie.isInWaterOrBubble()) {
         LivingEntity target = zombie.getTarget();
         if (target != null && target.isAlive()) {
            double dx = target.getX() - zombie.getX();
            double dz = target.getZ() - zombie.getZ();
            double distSqr = dx * dx + dz * dz;
            if (!(distSqr > 36.0) && !(distSqr < 0.04)) {
               double speedSqr = zombie.getDeltaMovement().x * zombie.getDeltaMovement().x + zombie.getDeltaMovement().z * zombie.getDeltaMovement().z;
               if (!zombie.horizontalCollision && speedSqr > 9.0E-4) {
                  return false;
               } else {
                  double len = Math.sqrt(distSqr);
                  double nx = dx / len;
                  double nz = dz / len;

                  for (double d = 0.35; d <= 1.25; d += 0.15) {
                     double x = zombie.getX() + nx * d;
                     double z = zombie.getZ() + nz * d;

                     for (double yOff : new double[]{0.5, 1.4}) {
                        BlockPos pos = BlockPos.containing(x, zombie.getY() + yOff, z);
                        if (isSeeThrough(StructureProbe.stateAt(zombie.level(), pos))) {
                           ClimbShared.faceYaw(zombie, ClimbShared.yawOf(dx, dz), 25.0F);
                           return true;
                        }
                     }
                  }

                  return false;
               }
            } else {
               return false;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   static boolean isSeeThrough(BlockState state) {
      if (state.isAir()) {
         return false;
      } else if (ZombiePursuitTags.isReachThrough(state)) {
         return true;
      } else {
         Block block = state.getBlock();
         return !(block instanceof DoorBlock) && !(block instanceof TrapDoorBlock) && !(block instanceof FenceGateBlock)
            ? false
            : !state.hasProperty(DoorBlock.OPEN) || !(Boolean)state.getValue(DoorBlock.OPEN);
      }
   }
}
