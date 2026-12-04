package com.example.zombiepursuit;

import net.minecraft.resources.ResourceLocation;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "zombies_are_runners",
   bus = EventBusSubscriber.Bus.GAME
)
public final class ZombieMemory {
   private static final String LOST_SINCE_KEY = "zombie_pursuit.memory_lost_since";
   private static final ResourceLocation RANGE_MODIFIER_ID = ResourceLocation.fromNamespaceAndPath(ZombiePursuitMod.MOD_ID, "long_memory_follow_range");

   private ZombieMemory() {
   }

   private static boolean applies(Mob mob) {
      if (mob instanceof Zombie zombie
         && (Boolean)ZombiePursuitConfig.ENABLE_MOD.get()
         && (Boolean)ZombiePursuitConfig.ENABLE_LONG_MEMORY.get()
         && (Boolean)ZombiePursuitConfig.ENABLE_CHASING.get()
         && !FallenSurvivorZombie.isFallen(zombie)) {
         return true;
      }

      return false;
   }

   public static boolean shouldKeepTarget(Mob mob, LivingEntity target) {
      if (applies(mob)
         && !mob.level().isClientSide()
         && target instanceof Player player
         && player.isAlive()
         && player.level() == mob.level()
         && mob.canAttack(player)) {
         double maxDist = (Double)ZombiePursuitConfig.MEMORY_DISTANCE.get();
         if (mob.distanceToSqr(player) > maxDist * maxDist) {
            return false;
         }

         CompoundTag data = ZombiePursuitData.of(mob);
         long now = mob.level().getGameTime();
         if (mob.getSensing().hasLineOfSight(player)) {
            data.remove("zombie_pursuit.memory_lost_since");
            return true;
         }

         if (!data.contains("zombie_pursuit.memory_lost_since")) {
            data.putLong("zombie_pursuit.memory_lost_since", now);
         }

         int seconds = (Integer)ZombiePursuitConfig.MEMORY_SECONDS.get();
         return seconds == 0 || now - data.getLong("zombie_pursuit.memory_lost_since") <= (long)seconds * 20L;
      }

      return false;
   }

   @SubscribeEvent
   public static void onLivingTick(EntityTickEvent.Post event) {
      if (event.getEntity() instanceof Zombie zombie && !zombie.level().isClientSide() && zombie.tickCount % 10 == 0) {
         AttributeInstance range = zombie.getAttribute(Attributes.FOLLOW_RANGE);
         if (range == null) {
            return;
         }

         boolean widen = applies(zombie) && zombie.getTarget() instanceof Player player && player.isAlive() && !zombie.getSensing().hasLineOfSight(player);
         AttributeModifier existing = range.getModifier(RANGE_MODIFIER_ID);
         if (!widen) {
            if (existing != null) {
               range.removeModifier(RANGE_MODIFIER_ID);
            }

            if (zombie.getTarget() == null) {
               ZombiePursuitData.of(zombie).remove("zombie_pursuit.memory_lost_since");
            }

            return;
         }

         double extra = Math.max(0.0, (Double)ZombiePursuitConfig.MEMORY_DISTANCE.get() - range.getBaseValue());
         if (existing == null || Math.abs(existing.amount() - extra) > 0.01) {
            if (existing != null) {
               range.removeModifier(RANGE_MODIFIER_ID);
            }

            range.addTransientModifier(new AttributeModifier(RANGE_MODIFIER_ID, extra, Operation.ADD_VALUE));
         }

         return;
      }
   }
}
