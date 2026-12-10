package com.example.zombiepursuit;

import net.minecraft.tags.EntityTypeTags;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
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
public final class ClownZombie {
   private static final String CLOWN_KEY = "zombie_pursuit.clown";
   private static final String STEP_CD_KEY = "zombie_pursuit.clown_step_cd";
   private static final String MUSIC_KEY = "zombie_pursuit.clown_music";
   private static final String ATTRACT_KEY = "zombie_pursuit.clown_attract";
   private static final String SKIN_KEY = "zombie_pursuit.clown_skin";
   public static final int SKIN_COUNT = 2;
   private static final double PATH_SPEED = 1.25;
   private static final double STOP_DISTANCE = 2.75;
   private static final int MUSIC_PACK_SIZE = 11;
   /** Ticks between two gather scans of one clown (staggered by entity id). */
   private static final int SCAN_INTERVAL = 8;
   public static final ZombieChannel<Boolean> CLOWN_DATA = ZombieChannel.flag("CLOWN_DATA");
   public static final ZombieChannel<Integer> CLOWN_SKIN_DATA = ZombieChannel.counter("CLOWN_SKIN_DATA");

   private ClownZombie() {
   }

   public static boolean isRegularZombie(Zombie zombie) {
      return zombie.getType() == EntityType.ZOMBIE;
   }

   public static boolean isClown(Zombie zombie) {
      if (!isRegularZombie(zombie)) {
         return false;
      } else {
         ensureData(zombie);
         return ZombiePursuitData.synced(zombie).get(CLOWN_DATA) ? true : ZombiePursuitData.of(zombie).getBoolean("zombie_pursuit.clown");
      }
   }

   public static boolean isAttracted(Zombie zombie) {
      // Gated on the master switch as well: attract markers are plain NBT, so with the mod off they would keep
      // suppressing the "calm down" branch forever.
      return (Boolean)ZombiePursuitConfig.ENABLE_MOD.get() && ZombiePursuitData.of(zombie).getBoolean("zombie_pursuit.clown_attract");
   }

   public static void setClown(Zombie zombie, boolean clown) {
      if (isRegularZombie(zombie)) {
         ensureData(zombie);
         if (clown) {
            if (RiotZombie.isRiot(zombie)) {
               RiotZombie.setRiot(zombie, false);
            }

            if (CedaZombie.isCeda(zombie)) {
               CedaZombie.setCeda(zombie, false);
            }
         }

         ZombiePursuitData.synced(zombie).set(CLOWN_DATA, clown);
         ZombiePursuitData.of(zombie).putBoolean("zombie_pursuit.clown", clown);
         if (clown) {
            ensureSkin(zombie);
         } else {
            ZombiePursuitData.of(zombie).remove("zombie_pursuit.clown_music");
            ZombiePursuitData.of(zombie).remove("zombie_pursuit.clown_skin");
            ZombiePursuitData.synced(zombie).set(CLOWN_SKIN_DATA, 0);
         }
      }
   }

   public static int getSkin(Zombie zombie) {
      if (!isClown(zombie)) {
         return 0;
      } else {
         ensureData(zombie);
         return ZombiePursuitData.of(zombie).contains("zombie_pursuit.clown_skin")
            ? Math.floorMod(ZombiePursuitData.of(zombie).getInt("zombie_pursuit.clown_skin"), 2)
            : Math.floorMod((Integer)ZombiePursuitData.synced(zombie).get(CLOWN_SKIN_DATA), 2);
      }
   }

   private static void ensureSkin(Zombie zombie) {
      ensureData(zombie);
      if (isClown(zombie)) {
         CompoundTag data = ZombiePursuitData.of(zombie);
         int skin;
         if (data.contains("zombie_pursuit.clown_skin")) {
            skin = Math.floorMod(data.getInt("zombie_pursuit.clown_skin"), 2);
         } else {
            skin = zombie.getRandom().nextInt(2);
            data.putInt("zombie_pursuit.clown_skin", skin);
         }

         if ((Integer)ZombiePursuitData.synced(zombie).get(CLOWN_SKIN_DATA) != skin) {
            ZombiePursuitData.synced(zombie).set(CLOWN_SKIN_DATA, skin);
         }
      }
   }

   public static void ensureData(Zombie zombie) {
      ZombiePursuitData.Sync data = ZombiePursuitData.synced(zombie);
      if (!data.hasItem(CLOWN_DATA)) {
         data.define(CLOWN_DATA, false);
      }

      if (!data.hasItem(CLOWN_SKIN_DATA)) {
         data.define(CLOWN_SKIN_DATA, 0);
      }
   }

   private static void applyFastSpeed(Mob mob) {
      double chase = (Double)ZombiePursuitConfig.CHASE_SPEED.get();
      AttributeInstance movement = mob.getAttribute(Attributes.MOVEMENT_SPEED);
      if (movement != null && movement.getBaseValue() != chase) {
         movement.setBaseValue(chase);
      }
   }

   @SubscribeEvent
   public static void onEntityJoin(EntityJoinLevelEvent event) {
      if (event.getEntity() instanceof Zombie zombie) {
         if (isRegularZombie(zombie)) {
            ensureData(zombie);
            boolean fromNbt = ZombiePursuitData.of(zombie).getBoolean("zombie_pursuit.clown");
            if ((Boolean)ZombiePursuitData.synced(zombie).get(CLOWN_DATA) != fromNbt) {
               ZombiePursuitData.synced(zombie).set(CLOWN_DATA, fromNbt);
            }

            if (fromNbt || (Boolean)ZombiePursuitData.synced(zombie).get(CLOWN_DATA)) {
               ensureSkin(zombie);
            }
         }
      }
   }

   @SubscribeEvent
   public static void onFinalizeSpawn(FinalizeSpawnEvent event) {
      if (event.getEntity() instanceof Zombie zombie) {
         if (isRegularZombie(zombie)) {
            if (!zombie.level().isClientSide()) {
               if ((Boolean)ZombiePursuitConfig.ENABLE_CLOWN_ZOMBIE.get()) {
                  CompoundTag state = ZombiePursuitData.of(zombie);
                  if (state.contains("zombie_pursuit.clown")) {
                     setClown(zombie, state.getBoolean("zombie_pursuit.clown"));
                  } else {
                     Holder<Biome> biome = zombie.level().getBiome(zombie.blockPosition());
                     if (biome.is(BiomeTags.IS_TAIGA)) {
                        boolean clown = zombie.getRandom().nextDouble() < (Double)ZombiePursuitConfig.CLOWN_ZOMBIE_SPAWN_CHANCE.get();
                        setClown(zombie, clown);
                     }
                  }
               }
            }
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onTick(EntityTickEvent.Post event) {
      if (event.getEntity() instanceof Zombie zombie) {
         if (!zombie.level().isClientSide() && zombie.isAlive()) {
            if (isClown(zombie)) {
               tickSteps(zombie);
               tickClown(zombie);
            } else if (isAttracted(zombie)) {
               LivingEntity target = zombie.getTarget();
               if (target instanceof Player player && player.isAlive() && !player.isSpectator() && !player.isCreative()) {
                  ZombiePursuitData.of(zombie).remove("zombie_pursuit.clown_attract");
                  return;
               }

               if (target != null && target.isAlive()) {
                  ZombiePursuitData.of(zombie).remove("zombie_pursuit.clown_attract");
               } else {
                  applyFastSpeed(zombie);
               }
            }
         }
      }
   }

   private static void tickSteps(Zombie zombie) {
      CompoundTag data = ZombiePursuitData.of(zombie);
      int cd = data.getInt("zombie_pursuit.clown_step_cd");
      if (cd > 0) {
         data.putInt("zombie_pursuit.clown_step_cd", cd - 1);
      } else if (zombie.onGround()) {
         if (!(zombie.getDeltaMovement().horizontalDistanceSqr() < 0.003)) {
            zombie.level()
               .playSound(
                  null,
                  zombie.getX(),
                  zombie.getY(),
                  zombie.getZ(),
                  (SoundEvent)ZombiePursuitSounds.CLOWN_STEP.get(),
                  SoundSource.HOSTILE,
                  0.3F,
                  0.95F + zombie.getRandom().nextFloat() * 0.1F
               );
            data.putInt("zombie_pursuit.clown_step_cd", ZombiePursuitEvents.isChasing(zombie) ? 6 : 10);
         }
      }
   }

   private static void tickClown(Zombie zombie) {
      if (zombie.level() instanceof ServerLevel level) {
         ensureSkin(zombie);
         if (!(Boolean)ZombiePursuitConfig.ENABLE_MOD.get()) {
            // stopMusic only broadcasts on the transition, so this releases the music once and costs nothing after.
            stopMusic(zombie);
            return;
         }
         // The gather scan is O(entity sections) — it walks every entity in a ~60 block cube — and the block below
         // it re-issues a navigation.moveTo (a full A*) for every attracted mob. Running that per tick per clown
         // was the single most expensive per-tick pattern in the mod. Stagger by entity id so a group of clowns
         // does not all scan on the same tick.
         if (((zombie.tickCount + zombie.getId()) % SCAN_INTERVAL) != 0) {
            return;
         }
         boolean aggressive = ZombiePursuitEvents.isChasing(zombie) && zombie.getTarget() != null && zombie.getTarget().isAlive();
         if (!aggressive) {
            stopMusic(zombie);
            clearAttract(level, zombie);
         } else {
            double radius = (Double)ZombiePursuitConfig.CLOWN_GATHER_RADIUS.get();
            double cx = zombie.getX();
            double cy = zombie.getY();
            double cz = zombie.getZ();
            AABB box = zombie.getBoundingBox().inflate(radius);
            List<Mob> undead = level.getEntitiesOfClass(Mob.class, box, m -> m.isAlive() && m != zombie && m.getType().is(EntityTypeTags.UNDEAD));
            LivingEntity clownTarget = zombie.getTarget();
            int packOnPlayer = 0;
            if (clownTarget instanceof Player playerTarget && playerTarget.isAlive() && !playerTarget.isSpectator()) {
               AABB packBox = zombie.getBoundingBox().inflate(radius);

               for (Zombie z : level.getEntitiesOfClass(Zombie.class, packBox, zx -> zx.isAlive())) {
                  LivingEntity t = z.getTarget();
                  if (t == playerTarget) {
                     packOnPlayer++;
                  }
               }
            }

            if (packOnPlayer >= MUSIC_PACK_SIZE) {
               startMusic(zombie);
               // Heartbeat: the playing state is per player and only transitions used to be sent, so a player who
               // walked into range after the clown started was never told, and one clown stopping muted the theme
               // while an overlapping clown was still playing. Re-sending every scan keeps the client's short
               // lease alive; it costs one small packet per player in range.
               broadcastMusic(zombie, true);
            } else {
               stopMusic(zombie);
            }

            for (Mob mob : undead) {
               if (mob instanceof Zombie otherZombie
                  && (isClown(otherZombie) || WorkerZombie.isWorker(otherZombie) || FallenSurvivorZombie.isFleeing(otherZombie))) {
                  continue;
               }

               LivingEntity mobTarget;
               boolean var10000;
               label84: {
                  mobTarget = mob.getTarget();
                  if (mobTarget instanceof Player p && p.isAlive() && !p.isSpectator() && !p.isCreative()) {
                     var10000 = true;
                     break label84;
                  }

                  var10000 = false;
               }

               boolean hasPlayerTarget = var10000;
               if (hasPlayerTarget) {
                  if (mob instanceof Zombie oz) {
                     ZombiePursuitData.of(oz).remove("zombie_pursuit.clown_attract");
                  }
               } else {
                  boolean inactive = mobTarget == null || !mobTarget.isAlive();
                  if (inactive) {
                     if (mob instanceof Zombie otherZombie) {
                        ZombiePursuitData.of(otherZombie).putBoolean("zombie_pursuit.clown_attract", true);
                     }

                     applyFastSpeed(mob);
                     double distSq = mob.distanceToSqr(cx, cy, cz);
                     if (distSq <= 7.5625) {
                        mob.getNavigation().stop();
                     } else if (mob.getNavigation().isDone()) {
                        // Only ask for a new path when the mob has none: moveTo() runs a full A* search, and this
                        // ran for every attracted mob on every tick before.
                        mob.getNavigation().moveTo(cx, cy, cz, 1.25);
                     }
                  }
               }
            }
         }
      }
   }

   private static void clearAttract(ServerLevel level, Zombie clown) {
      double radius = (Double)ZombiePursuitConfig.CLOWN_GATHER_RADIUS.get() + 8.0;
      AABB box = clown.getBoundingBox().inflate(radius);

      for (Zombie z : level.getEntitiesOfClass(Zombie.class, box)) {
         ZombiePursuitData.of(z).remove("zombie_pursuit.clown_attract");
      }
   }

   private static void startMusic(Zombie zombie) {
      CompoundTag data = ZombiePursuitData.of(zombie);
      if (!data.getBoolean("zombie_pursuit.clown_music")) {
         data.putBoolean("zombie_pursuit.clown_music", true);
         broadcastMusic(zombie, true);
      }
   }

   private static void stopMusic(Zombie zombie) {
      CompoundTag data = ZombiePursuitData.of(zombie);
      if (data.getBoolean("zombie_pursuit.clown_music")) {
         data.putBoolean("zombie_pursuit.clown_music", false);
         broadcastMusic(zombie, false);
      }
   }

   private static void broadcastMusic(Zombie zombie, boolean playing) {
      if (zombie.level() instanceof ServerLevel level) {
         for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(zombie) <= 16384.0) {
               ZombiePursuitNetwork.sendClownMusic(player, playing);
            }
         }
      }
   }

   @SubscribeEvent
   public static void onHurt(LivingDamageEvent.Pre event) {
      if (event.getEntity() instanceof Zombie zombie) {
         if (!zombie.level().isClientSide() && isClown(zombie)) {
            zombie.level()
               .playSound(
                  null,
                  zombie.getX(),
                  zombie.getY(),
                  zombie.getZ(),
                  (SoundEvent)ZombiePursuitSounds.CLOWN_DAMAGED.get(),
                  SoundSource.HOSTILE,
                  0.9F,
                  1.0F
               );
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOW
   )
   public static void onDeath(LivingDeathEvent event) {
      if (event.getEntity() instanceof Zombie zombie) {
         if (!zombie.level().isClientSide() && isClown(zombie)) {
            stopMusic(zombie);
            if (zombie.level() instanceof ServerLevel level) {
               clearAttract(level, zombie);
            }
         }
      }
   }
}
