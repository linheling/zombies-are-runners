package com.example.zombiepursuit;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Zombie;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;
import net.minecraft.core.registries.BuiltInRegistries;

@EventBusSubscriber(
   modid = "zombies_are_runners",
   bus = EventBusSubscriber.Bus.GAME
)
public final class WorkerZombie {
   private static final String WORKER_KEY = "zombie_pursuit.worker";
   private static final ResourceLocation PIPE_BOMB_ID = ResourceLocation.fromNamespaceAndPath("left_for_throwables", "pipe_bomb");
   public static final ZombieChannel<Boolean> WORKER_DATA = ZombieChannel.flag("WORKER_DATA");

   private WorkerZombie() {
   }

   public static boolean isRegularZombie(Zombie zombie) {
      return zombie.getType() == EntityType.ZOMBIE;
   }

   public static boolean isWorker(Zombie zombie) {
      if (!isRegularZombie(zombie)) {
         return false;
      } else {
         ensureData(zombie);
         return ZombiePursuitData.synced(zombie).get(WORKER_DATA) ? true : ZombiePursuitData.of(zombie).getBoolean("zombie_pursuit.worker");
      }
   }

   public static void setWorker(Zombie zombie, boolean worker) {
      if (isRegularZombie(zombie)) {
         ensureData(zombie);
         if (worker) {
            if (RiotZombie.isRiot(zombie)) {
               RiotZombie.setRiot(zombie, false);
            }

            if (CedaZombie.isCeda(zombie)) {
               CedaZombie.setCeda(zombie, false);
            }

            if (ClownZombie.isClown(zombie)) {
               ClownZombie.setClown(zombie, false);
            }
         }

         ZombiePursuitData.synced(zombie).set(WORKER_DATA, worker);
         ZombiePursuitData.of(zombie).putBoolean("zombie_pursuit.worker", worker);
      }
   }

   public static void ensureData(Zombie zombie) {
      ZombiePursuitData.Sync data = ZombiePursuitData.synced(zombie);
      if (!data.hasItem(WORKER_DATA)) {
         data.define(WORKER_DATA, false);
      }
   }

   @SubscribeEvent
   public static void onEntityJoin(EntityJoinLevelEvent event) {
      if (event.getEntity() instanceof Zombie zombie) {
         if (isRegularZombie(zombie)) {
            ensureData(zombie);
            boolean fromNbt = ZombiePursuitData.of(zombie).getBoolean("zombie_pursuit.worker");
            if ((Boolean)ZombiePursuitData.synced(zombie).get(WORKER_DATA) != fromNbt) {
               ZombiePursuitData.synced(zombie).set(WORKER_DATA, fromNbt);
            }
         }
      }
   }

   @SubscribeEvent
   public static void onFinalizeSpawn(FinalizeSpawnEvent event) {
      if (event.getEntity() instanceof Zombie zombie) {
         if (isRegularZombie(zombie)) {
            if (!zombie.level().isClientSide()) {
               if ((Boolean)ZombiePursuitConfig.ENABLE_WORKER_ZOMBIE.get()) {
                  CompoundTag state = ZombiePursuitData.of(zombie);
                  if (state.contains("zombie_pursuit.worker")) {
                     setWorker(zombie, state.getBoolean("zombie_pursuit.worker"));
                  } else if (!ClownZombie.isClown(zombie) && !RiotZombie.isRiot(zombie) && !CedaZombie.isCeda(zombie)) {
                     boolean worker = zombie.getRandom().nextDouble() < (Double)ZombiePursuitConfig.WORKER_ZOMBIE_SPAWN_CHANCE.get();
                     setWorker(zombie, worker);
                  }
               }
            }
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onWorkerTick(EntityTickEvent.Post event) {
      if (event.getEntity() instanceof Zombie zombie) {
         if (!zombie.level().isClientSide()) {
            if (isWorker(zombie)) {
               boolean bombNearby = !zombie.level().getEntities(zombie, zombie.getBoundingBox().inflate(30.0), WorkerZombie::isPipeBomb).isEmpty();
               if (bombNearby) {
                  PathNavigation navigation = zombie.getNavigation();
                  if (!navigation.isDone()) {
                     navigation.stop();
                  }
               }
            }
         }
      }
   }

   private static boolean isPipeBomb(Entity entity) {
      ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
      return PIPE_BOMB_ID.equals(id);
   }
}
