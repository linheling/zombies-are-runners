package com.example.zombiepursuit;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "zombies_are_runners",
   bus = EventBusSubscriber.Bus.GAME
)
public final class CedaZombie {
   private static final String CEDA_KEY = "zombie_pursuit.ceda";
   private static final String FIRE_EXPOSE_KEY = "zombie_pursuit.ceda_fire_ticks";
   private static final String SKIN_KEY = "zombie_pursuit.ceda_skin";
   private static final int FIRE_SAFE_TICKS = 1200;
   public static final int SKIN_COUNT = 4;
   public static final ZombieChannel<Boolean> CEDA_DATA = ZombieChannel.flag("CEDA_DATA");
   public static final ZombieChannel<Integer> CEDA_SKIN_DATA = ZombieChannel.counter("CEDA_SKIN_DATA");

   private CedaZombie() {
   }

   public static boolean isRegularZombie(Zombie zombie) {
      return zombie.getType() == EntityType.ZOMBIE;
   }

   public static boolean isCeda(Zombie zombie) {
      if (!isRegularZombie(zombie)) {
         return false;
      } else {
         ensureData(zombie);
         return ZombiePursuitData.synced(zombie).get(CEDA_DATA) ? true : ZombiePursuitData.of(zombie).getBoolean("zombie_pursuit.ceda");
      }
   }

   public static void setCeda(Zombie zombie, boolean ceda) {
      if (isRegularZombie(zombie)) {
         ensureData(zombie);
         if (ceda && RiotZombie.isRiot(zombie)) {
            RiotZombie.setRiot(zombie, false);
         }

         ZombiePursuitData.synced(zombie).set(CEDA_DATA, ceda);
         ZombiePursuitData.of(zombie).putBoolean("zombie_pursuit.ceda", ceda);
         if (ceda) {
            int skin;
            if (ZombiePursuitData.of(zombie).contains("zombie_pursuit.ceda_skin")) {
               skin = ZombiePursuitData.of(zombie).getInt("zombie_pursuit.ceda_skin");
            } else {
               skin = zombie.getRandom().nextInt(4);
               ZombiePursuitData.of(zombie).putInt("zombie_pursuit.ceda_skin", skin);
            }

            skin = Math.floorMod(skin, 4);
            ZombiePursuitData.synced(zombie).set(CEDA_SKIN_DATA, skin);
            ZombiePursuitData.of(zombie).putInt("zombie_pursuit.ceda_skin", skin);
         } else {
            ZombiePursuitData.of(zombie).remove("zombie_pursuit.ceda_fire_ticks");
            ZombiePursuitData.of(zombie).remove("zombie_pursuit.ceda_skin");
            ZombiePursuitData.synced(zombie).set(CEDA_SKIN_DATA, 0);
         }
      }
   }

   public static int getSkin(Zombie zombie) {
      if (!isCeda(zombie)) {
         return 0;
      } else {
         ensureData(zombie);
         int skin = (Integer)ZombiePursuitData.synced(zombie).get(CEDA_SKIN_DATA);
         if (skin == 0 && ZombiePursuitData.of(zombie).contains("zombie_pursuit.ceda_skin")) {
            skin = ZombiePursuitData.of(zombie).getInt("zombie_pursuit.ceda_skin");
         }

         return Math.floorMod(skin, 4);
      }
   }

   public static void ensureData(Zombie zombie) {
      ZombiePursuitData.Sync data = ZombiePursuitData.synced(zombie);
      if (!data.hasItem(CEDA_DATA)) {
         data.define(CEDA_DATA, false);
      }

      if (!data.hasItem(CEDA_SKIN_DATA)) {
         data.define(CEDA_SKIN_DATA, 0);
      }
   }

   private static boolean isSuitIntact(Zombie zombie) {
      return isCeda(zombie) && ZombiePursuitData.of(zombie).getInt("zombie_pursuit.ceda_fire_ticks") < 1200;
   }

   @SubscribeEvent
   public static void onEntityJoin(EntityJoinLevelEvent event) {
      if (event.getEntity() instanceof Zombie zombie) {
         if (isRegularZombie(zombie)) {
            ensureData(zombie);
            boolean fromNbt = ZombiePursuitData.of(zombie).getBoolean("zombie_pursuit.ceda");
            if ((Boolean)ZombiePursuitData.synced(zombie).get(CEDA_DATA) != fromNbt) {
               ZombiePursuitData.synced(zombie).set(CEDA_DATA, fromNbt);
            }

            if (fromNbt) {
               int skin = ZombiePursuitData.of(zombie).getInt("zombie_pursuit.ceda_skin");
               skin = Math.floorMod(skin, 4);
               if ((Integer)ZombiePursuitData.synced(zombie).get(CEDA_SKIN_DATA) != skin) {
                  ZombiePursuitData.synced(zombie).set(CEDA_SKIN_DATA, skin);
               }
            }
         }
      }
   }

   @SubscribeEvent
   public static void onFinalizeSpawn(FinalizeSpawnEvent event) {
      if (event.getEntity() instanceof Zombie zombie) {
         if (isRegularZombie(zombie)) {
            if (!zombie.level().isClientSide()) {
               if ((Boolean)ZombiePursuitConfig.ENABLE_CEDA_ZOMBIE.get()) {
                  CompoundTag state = ZombiePursuitData.of(zombie);
                  if (state.contains("zombie_pursuit.ceda")) {
                     setCeda(zombie, state.getBoolean("zombie_pursuit.ceda"));
                  } else {
                     boolean ceda = zombie.getRandom().nextDouble() < (Double)ZombiePursuitConfig.CEDA_ZOMBIE_SPAWN_CHANCE.get();
                     setCeda(zombie, ceda);
                  }
               }
            }
         }
      }
   }

   @SubscribeEvent
   public static void onTick(EntityTickEvent.Post event) {
      if (event.getEntity() instanceof Zombie zombie) {
         if (!zombie.level().isClientSide() && isCeda(zombie)) {
            CompoundTag data = ZombiePursuitData.of(zombie);
            boolean exposed = zombie.isOnFire() || zombie.getRemainingFireTicks() > 0 || zombie.isInLava() || isInFireBlock(zombie);
            if (exposed) {
               data.putInt("zombie_pursuit.ceda_fire_ticks", data.getInt("zombie_pursuit.ceda_fire_ticks") + 1);
            } else {
               data.putInt("zombie_pursuit.ceda_fire_ticks", 0);
            }

            if (isSuitIntact(zombie)) {
               zombie.clearFire();
               zombie.setRemainingFireTicks(0);
            }
         }
      }
   }

   private static boolean isInFireBlock(Zombie zombie) {
      BlockPos feet = zombie.blockPosition();
      BlockPos body = BlockPos.containing(zombie.getX(), zombie.getY() + 0.5, zombie.getZ());
      return isFireOrLava(zombie.level().getBlockState(feet))
         || isFireOrLava(zombie.level().getBlockState(body))
         || isFireOrLava(zombie.level().getBlockState(feet.above()));
   }

   private static boolean isFireOrLava(BlockState state) {
      if (state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE) || state.is(Blocks.LAVA)) {
         return true;
      } else {
         return state.getBlock() instanceof CampfireBlock && state.hasProperty(CampfireBlock.LIT) && state.getValue(CampfireBlock.LIT)
            ? true
            : state.getFluidState().is(FluidTags.LAVA);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onAttack(LivingIncomingDamageEvent event) {
      if (event.getEntity() instanceof Zombie zombie) {
         if (!zombie.level().isClientSide()) {
            if (isFireDamage(event.getSource())) {
               if (isSuitIntact(zombie)) {
                  event.setCanceled(true);
                  zombie.clearFire();
                  zombie.setRemainingFireTicks(0);
               }
            }
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onHurt(LivingDamageEvent.Pre event) {
      if (event.getEntity() instanceof Zombie zombie) {
         if (!zombie.level().isClientSide()) {
            if (isFireDamage(event.getSource())) {
               if (isSuitIntact(zombie)) {
                  event.setNewDamage(0.0F);
                  zombie.clearFire();
                  zombie.setRemainingFireTicks(0);
               }
            }
         }
      }
   }

   private static boolean isFireDamage(DamageSource source) {
      if (source.is(DamageTypeTags.IS_FIRE)) {
         return true;
      } else {
         String id = source.getMsgId();
         if (id == null) {
            return false;
         } else {
            String lower = id.toLowerCase();
            return lower.contains("onfire")
               || lower.contains("in_fire")
               || lower.contains("in_lava")
               || lower.contains("lava")
               || lower.contains("hotfloor")
               || lower.contains("hot_floor");
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOW
   )
   public static void onDeath(LivingDeathEvent event) {
      if (event.getEntity() instanceof Zombie zombie) {
         if (!zombie.level().isClientSide() && isCeda(zombie)) {
            if (!event.isCanceled()) {
               zombie.level()
                  .playSound(
                     null,
                     zombie.getX(),
                     zombie.getY(),
                     zombie.getZ(),
                     (SoundEvent)ZombiePursuitSounds.CEDA_DEFLATE.get(),
                     SoundSource.PLAYERS,
                     0.85F,
                     1.0F
                  );
            }
         }
      }
   }
}
