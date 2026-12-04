package com.example.zombiepursuit;

import java.lang.reflect.Field;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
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
public final class RiotZombie {
   private static final String RIOT_KEY = "zombie_pursuit.riot";
   private static final double FRONT_DOT_MIN = 0.5;
   public static final ZombieChannel<Boolean> RIOT_DATA = ZombieChannel.flag("RIOT_DATA");
   private static final String TACZ_BULLET = "com.tacz.guns.entity.EntityKineticBullet";

   private RiotZombie() {
   }

   public static boolean isRegularZombie(Zombie zombie) {
      return zombie.getType() == EntityType.ZOMBIE;
   }

   public static boolean isRiot(Zombie zombie) {
      if (!isRegularZombie(zombie)) {
         return false;
      } else {
         ensureRiotData(zombie);
         return (Boolean)ZombiePursuitData.synced(zombie).get(RIOT_DATA);
      }
   }

   public static void setRiot(Zombie zombie, boolean riot) {
      if (isRegularZombie(zombie)) {
         ensureRiotData(zombie);
         if (riot && CedaZombie.isCeda(zombie)) {
            CedaZombie.setCeda(zombie, false);
         }

         ZombiePursuitData.synced(zombie).set(RIOT_DATA, riot);
         ZombiePursuitData.of(zombie).putBoolean("zombie_pursuit.riot", riot);
      }
   }

   public static void ensureRiotData(Zombie zombie) {
      ZombiePursuitData.Sync data = ZombiePursuitData.synced(zombie);
      if (!data.hasItem(RIOT_DATA)) {
         data.define(RIOT_DATA, false);
      }
   }

   @SubscribeEvent
   public static void onEntityJoin(EntityJoinLevelEvent event) {
      if (event.getEntity() instanceof Zombie zombie) {
         if (isRegularZombie(zombie)) {
            ensureRiotData(zombie);
            boolean fromNbt = ZombiePursuitData.of(zombie).getBoolean("zombie_pursuit.riot");
            if ((Boolean)ZombiePursuitData.synced(zombie).get(RIOT_DATA) != fromNbt) {
               ZombiePursuitData.synced(zombie).set(RIOT_DATA, fromNbt);
            }
         }
      }
   }

   @SubscribeEvent
   public static void onFinalizeSpawn(FinalizeSpawnEvent event) {
      if (event.getEntity() instanceof Zombie zombie) {
         if (isRegularZombie(zombie)) {
            if (!zombie.level().isClientSide()) {
               if ((Boolean)ZombiePursuitConfig.ENABLE_RIOT_ZOMBIE.get()) {
                  CompoundTag state = ZombiePursuitData.of(zombie);
                  if (state.contains("zombie_pursuit.riot")) {
                     setRiot(zombie, state.getBoolean("zombie_pursuit.riot"));
                  } else {
                     boolean riot = zombie.getRandom().nextDouble() < (Double)ZombiePursuitConfig.RIOT_ZOMBIE_SPAWN_CHANCE.get();
                     setRiot(zombie, riot);
                  }
               }
            }
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGH
   )
   public static void onLivingAttack(LivingIncomingDamageEvent event) {
      if (event.getEntity() instanceof Zombie zombie) {
         if (!zombie.level().isClientSide()) {
            if (isRiot(zombie)) {
               DamageSource source = event.getSource();
               if (isProjectileLike(source)) {
                  if (!isShieldBypass(source)) {
                     if (isFrontHit(zombie, source)) {
                        event.setCanceled(true);
                     }
                  }
               }
            }
         }
      }
   }

   private static boolean isProjectileLike(DamageSource source) {
      if (source.is(DamageTypeTags.IS_PROJECTILE)) {
         return true;
      } else {
         Entity direct = source.getDirectEntity();
         if (direct != null && isTaczBulletEntity(direct)) {
            return true;
         } else {
            String msg = source.getMsgId();
            if (msg != null) {
               String lower = msg.toLowerCase();
               if (lower.contains("tacz") || lower.contains("bullet") || lower.contains("gun")) {
                  return true;
               }
            }

            return false;
         }
      }
   }

   private static boolean isTaczBulletEntity(Entity entity) {
      ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
      if (id != null && "tacz".equals(id.getNamespace())) {
         return true;
      } else {
         String name = entity.getClass().getName();
         return "com.tacz.guns.entity.EntityKineticBullet".equals(name) || name.endsWith("EntityKineticBullet");
      }
   }

   private static boolean isShieldBypass(DamageSource source) {
      if (source.is(DamageTypeTags.IS_EXPLOSION)) {
         return true;
      } else {
         String msg = source.getMsgId();
         if (msg != null) {
            String lower = msg.toLowerCase();
            if (lower.contains("ignore_armor") || lower.contains("bullet_ignore_armor") || lower.contains("void_ignore_armor")) {
               return true;
            }

            if (containsExplosiveKeyword(lower)) {
               return true;
            }
         }

         Entity direct = source.getDirectEntity();
         return direct != null && isTaczBulletEntity(direct) && taczBulletBypasses(direct);
      }
   }

   private static boolean taczBulletBypasses(Entity bullet) {
      try {
         Class<?> cls = bullet.getClass();
         if (!"com.tacz.guns.entity.EntityKineticBullet".equals(cls.getName()) && !cls.getName().endsWith("EntityKineticBullet")) {
            cls = Class.forName("com.tacz.guns.entity.EntityKineticBullet", false, bullet.getClass().getClassLoader());
            if (!cls.isInstance(bullet)) {
               return false;
            }
         }

         Field explosion = findField(cls, "explosion");
         if (explosion != null) {
            explosion.setAccessible(true);
            if (explosion.getBoolean(bullet)) {
               return true;
            }
         }

         Field armorIgnore = findField(cls, "armorIgnore");
         if (armorIgnore != null) {
            armorIgnore.setAccessible(true);
            float value = armorIgnore.getFloat(bullet);
            if (value >= 0.35F) {
               return true;
            }
         }
      } catch (Throwable var5) {
      }

      return false;
   }

   private static Field findField(Class<?> cls, String name) {
      for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
         try {
            return c.getDeclaredField(name);
         } catch (NoSuchFieldException var4) {
         }
      }

      return null;
   }

   private static boolean containsExplosiveKeyword(String s) {
      return s.contains("explod")
         || s.contains("explosive")
         || s.contains("grenade")
         || s.contains("rpg")
         || s.contains("rocket")
         || s.contains("missile")
         || s.contains("launcher")
         || s.contains("he_")
         || s.contains("_he")
         || s.contains("tnt")
         || s.contains("cannon")
         || s.contains("bazooka")
         || s.contains("warhead");
   }

   private static boolean isFrontHit(Zombie zombie, DamageSource source) {
      Vec3 sourceDir = resolveAttackDirection(zombie, source);
      if (sourceDir == null) {
         return false;
      } else {
         float yaw = zombie.yBodyRot;
         double yawRad = Math.toRadians((double)yaw);
         Vec3 forward = new Vec3(-Math.sin(yawRad), 0.0, Math.cos(yawRad));
         return sourceDir.dot(forward) >= 0.5;
      }
   }

   private static Vec3 resolveAttackDirection(Zombie zombie, DamageSource source) {
      Entity projectile = source.getDirectEntity();
      Entity shooter = source.getEntity();
      if (shooter != null && shooter != zombie) {
         Vec3 to = shooter.position().subtract(zombie.position());
         to = new Vec3(to.x, 0.0, to.z);
         if (to.lengthSqr() > 1.0E-4) {
            return to.normalize();
         }
      }

      if (projectile != null) {
         Vec3 vel = projectile.getDeltaMovement();
         Vec3 horiz = new Vec3(vel.x, 0.0, vel.z);
         if (horiz.lengthSqr() > 1.0E-6) {
            return horiz.normalize().scale(-1.0);
         }

         Vec3 to = projectile.position().subtract(zombie.position());
         to = new Vec3(to.x, 0.0, to.z);
         if (to.lengthSqr() > 0.04) {
            return to.normalize();
         }
      }

      return null;
   }
}
