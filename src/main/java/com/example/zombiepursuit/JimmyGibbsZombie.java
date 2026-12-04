package com.example.zombiepursuit;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Zombie;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "zombies_are_runners",
   bus = EventBusSubscriber.Bus.GAME
)
public final class JimmyGibbsZombie {
   private static final String JIMMY_KEY = "zombie_pursuit.jimmy_gibbs";
   private static final String JIMMY_HP_APPLIED = "zombie_pursuit.jimmy_hp";
   private static final double HEALTH_MULTIPLIER = 6.0;
   public static final ZombieChannel<Boolean> JIMMY_DATA = ZombieChannel.flag("JIMMY_DATA");

   private JimmyGibbsZombie() {
   }

   public static boolean isHusk(Zombie zombie) {
      return zombie.getType() == EntityType.HUSK || zombie instanceof Husk;
   }

   public static boolean isJimmy(Zombie zombie) {
      if (!isHusk(zombie)) {
         return false;
      } else {
         ensureData(zombie);
         return (Boolean)ZombiePursuitData.synced(zombie).get(JIMMY_DATA);
      }
   }

   public static void setJimmy(Zombie zombie, boolean jimmy) {
      if (isHusk(zombie)) {
         ensureData(zombie);
         ZombiePursuitData.synced(zombie).set(JIMMY_DATA, jimmy);
         ZombiePursuitData.of(zombie).putBoolean("zombie_pursuit.jimmy_gibbs", jimmy);
         if (jimmy) {
            applyStats(zombie);
         }
      }
   }

   public static void ensureData(Zombie zombie) {
      ZombiePursuitData.Sync data = ZombiePursuitData.synced(zombie);
      if (!data.hasItem(JIMMY_DATA)) {
         data.define(JIMMY_DATA, false);
      }
   }

   private static void applyStats(Zombie zombie) {
      CompoundTag tag = ZombiePursuitData.of(zombie);
      if (!tag.getBoolean("zombie_pursuit.jimmy_hp")) {
         AttributeInstance maxHealth = zombie.getAttribute(Attributes.MAX_HEALTH);
         if (maxHealth != null) {
            double base = maxHealth.getBaseValue();
            maxHealth.setBaseValue(base * 6.0);
            zombie.setHealth(zombie.getMaxHealth());
         }

         tag.putBoolean("zombie_pursuit.jimmy_hp", true);
         zombie.clearFire();
         zombie.setRemainingFireTicks(0);
      }
   }

   @SubscribeEvent
   public static void onEntityJoin(EntityJoinLevelEvent event) {
      if (event.getEntity() instanceof Zombie zombie) {
         if (isHusk(zombie)) {
            ensureData(zombie);
            boolean fromNbt = ZombiePursuitData.of(zombie).getBoolean("zombie_pursuit.jimmy_gibbs");
            if ((Boolean)ZombiePursuitData.synced(zombie).get(JIMMY_DATA) != fromNbt) {
               ZombiePursuitData.synced(zombie).set(JIMMY_DATA, fromNbt);
            }

            if (fromNbt) {
               applyStats(zombie);
            }
         }
      }
   }

   @SubscribeEvent
   public static void onFinalizeSpawn(FinalizeSpawnEvent event) {
      if (event.getEntity() instanceof Zombie zombie) {
         if (isHusk(zombie)) {
            if (!zombie.level().isClientSide()) {
               if ((Boolean)ZombiePursuitConfig.ENABLE_JIMMY_GIBBS.get()) {
                  CompoundTag state = ZombiePursuitData.of(zombie);
                  if (state.contains("zombie_pursuit.jimmy_gibbs")) {
                     setJimmy(zombie, state.getBoolean("zombie_pursuit.jimmy_gibbs"));
                  } else {
                     boolean jimmy = zombie.getRandom().nextDouble() < (Double)ZombiePursuitConfig.JIMMY_GIBBS_SPAWN_CHANCE.get();
                     setJimmy(zombie, jimmy);
                  }
               }
            }
         }
      }
   }

   @SubscribeEvent
   public static void onTick(EntityTickEvent.Post event) {
      if (event.getEntity() instanceof Zombie zombie) {
         if (isJimmy(zombie)) {
            if (zombie.isOnFire() || zombie.getRemainingFireTicks() > 0) {
               zombie.clearFire();
               zombie.setRemainingFireTicks(0);
            }
         }
      }
   }

   @SubscribeEvent
   public static void onAttack(LivingIncomingDamageEvent event) {
      if (event.getEntity() instanceof Zombie zombie) {
         if (isJimmy(zombie)) {
            DamageSource source = event.getSource();
            if (source.is(DamageTypeTags.IS_FIRE)) {
               event.setCanceled(true);
               zombie.clearFire();
            }
         }
      }
   }
}
