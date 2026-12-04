package com.example.zombiepursuit;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "zombies_are_runners",
   bus = EventBusSubscriber.Bus.GAME
)
public final class ZombieSqueeze {
   public static final int TRANSITION_TICKS = 6;
   public static final int PRONE_THRESHOLD = 3;
   public static final float PRONE_HEIGHT = 0.5F;
   public static final float PRONE_EYE_HEIGHT = 0.3F;
   public static final float DUCK_HEIGHT = 1.5F;
   public static final float DUCK_EYE_HEIGHT = 1.27F;
   private static final double[] SLOW = new double[]{0.0, -0.22, -0.38, -0.55};
   private static final ResourceLocation SPEED_ID = ResourceLocation.fromNamespaceAndPath(ZombiePursuitMod.MOD_ID, "squeeze_slowdown");
   private static final String SPEED_LEVEL_KEY = "zombie_pursuit.squeeze_speed_level";
   public static final ZombieChannel<Integer> PRONE_TICKS = ZombieChannel.counter("PRONE_TICKS");
   public static final ZombieChannel<Integer> DUCK_TICKS = ZombieChannel.counter("DUCK_TICKS");
   private static final String LEVEL_KEY = "zombie_pursuit.squeeze_level";
   private static final String HOLD_KEY = "zombie_pursuit.squeeze_hold";
   private static final String WP_X = "zombie_pursuit.squeeze_wp_x";
   private static final String WP_Y = "zombie_pursuit.squeeze_wp_y";
   private static final String WP_Z = "zombie_pursuit.squeeze_wp_z";
   private static final String WP_SET = "zombie_pursuit.squeeze_wp_set";
   private static final String APPLIED_KEY = "zombie_pursuit.squeeze_prone_applied";
   private static final String PREV_KEY = "zombie_pursuit.squeeze_prev";
   private static final String CURR_KEY = "zombie_pursuit.squeeze_curr";
   private static final String DUCK_PREV_KEY = "zombie_pursuit.squeeze_duck_prev";
   private static final String DUCK_CURR_KEY = "zombie_pursuit.squeeze_duck_curr";
   private static final String DUCK_APPLIED_KEY = "zombie_pursuit.squeeze_duck_applied";
   private static final double STEER_RANGE = 40.0;
   private static final int HOLD_TICKS = 20;

   private ZombieSqueeze() {
   }

   private static boolean hasData(Zombie z) {
      ZombiePursuitData.Sync data = ZombiePursuitData.synced(z);
      return data != null && data.hasItem(PRONE_TICKS) && data.hasItem(DUCK_TICKS);
   }

   private static void ensureData(Zombie z) {
      ZombiePursuitData.Sync data = ZombiePursuitData.synced(z);
      if (!data.hasItem(PRONE_TICKS)) {
         data.define(PRONE_TICKS, 0);
      }

      if (!data.hasItem(DUCK_TICKS)) {
         data.define(DUCK_TICKS, 0);
      }
   }

   private static int duckTicks(Zombie z) {
      return hasData(z) ? (Integer)ZombiePursuitData.synced(z).get(DUCK_TICKS) : 0;
   }

   public static boolean isDuck(Zombie z) {
      return duckTicks(z) >= 3;
   }

   public static float duckAmount(Zombie z, float partialTick) {
      if (!hasData(z)) {
         return 0.0F;
      } else {
         // prev/curr are maintained by the client tick only (see onTick); the server has to use the raw counter.
         float v;
         if (z.level().isClientSide()) {
            CompoundTag data = ZombiePursuitData.of(z);
            v = Mth.lerp(partialTick, (float)data.getInt(DUCK_PREV_KEY), (float)data.getInt(DUCK_CURR_KEY));
         } else {
            v = (float)duckTicks(z);
         }

         return ease(Mth.clamp(v / 6.0F, 0.0F, 1.0F));
      }
   }

   public static boolean isSqueezed(Zombie z) {
      return isDuck(z) || isProne(z) || HuskCrawl.isLow(z);
   }

   private static int proneTicks(Zombie z) {
      return hasData(z) ? (Integer)ZombiePursuitData.synced(z).get(PRONE_TICKS) : 0;
   }

   public static boolean isProne(Zombie z) {
      return proneTicks(z) >= 3;
   }

   public static float eyeHeight(Zombie z) {
      if (isProne(z)) {
         return 0.3F;
      } else {
         return HuskCrawl.isLow(z) ? 0.8F : 1.27F;
      }
   }

   public static float amount(Zombie z, float partialTick) {
      if (!hasData(z)) {
         return 0.0F;
      } else {
         // prev/curr are maintained by the client tick only (see onTick); the server has to use the raw counter.
         float v;
         if (z.level().isClientSide()) {
            CompoundTag data = ZombiePursuitData.of(z);
            v = Mth.lerp(partialTick, (float)data.getInt(PREV_KEY), (float)data.getInt(CURR_KEY));
         } else {
            v = (float)proneTicks(z);
         }

         return ease(Mth.clamp(v / 6.0F, 0.0F, 1.0F));
      }
   }

   private static float ease(float t) {
      return t * t * (3.0F - 2.0F * t);
   }

   public static boolean wantsCrouch(Zombie z) {
      return ZombiePursuitData.of(z).getInt("zombie_pursuit.squeeze_level") >= 2 || proneTicks(z) > 0;
   }

   @SubscribeEvent
   public static void onJoin(EntityJoinLevelEvent event) {
      if (event.getEntity() instanceof Zombie zombie) {
         ensureData(zombie);
      }
   }

   @SubscribeEvent
   public static void onTick(EntityTickEvent.Post event) {
      if (event.getEntity() instanceof Zombie zombie) {
         ensureData(zombie);
         CompoundTag var5 = ZombiePursuitData.of(zombie);
         if (zombie.level().isClientSide()) {
            var5.putInt("zombie_pursuit.squeeze_prev", var5.getInt("zombie_pursuit.squeeze_curr"));
            var5.putInt("zombie_pursuit.squeeze_curr", proneTicks(zombie));
            var5.putInt("zombie_pursuit.squeeze_duck_prev", var5.getInt("zombie_pursuit.squeeze_duck_curr"));
            var5.putInt("zombie_pursuit.squeeze_duck_curr", duckTicks(zombie));
         } else {
            serverTick(zombie, var5);
         }

         boolean prone = isProne(zombie);
         boolean duck = isDuck(zombie);
         if (var5.getBoolean("zombie_pursuit.squeeze_prone_applied") != prone || var5.getBoolean("zombie_pursuit.squeeze_duck_applied") != duck) {
            var5.putBoolean("zombie_pursuit.squeeze_prone_applied", prone);
            var5.putBoolean("zombie_pursuit.squeeze_duck_applied", duck);
            zombie.refreshDimensions();
         }
      }
   }

   private static boolean fits(Zombie z, Vec3 pos, float height) {
      AABB box = EntityDimensions.scalable(0.6F, height).makeBoundingBox(pos);
      return StructureProbe.canOccupy(z, box);
   }

   private static int levelAt(Zombie z, Vec3 pos) {
      if (fits(z, pos, 1.95F)) {
         return 0;
      } else if (fits(z, pos, 1.5F)) {
         return 1;
      } else if (fits(z, pos, 1.0F)) {
         return 2;
      } else {
         return fits(z, pos, 0.5F) ? 3 : 4;
      }
   }

   private static boolean hasFloor(Zombie z, Vec3 q) {
      AABB below = new AABB(q.x - 0.25, q.y - 0.06, q.z - 0.25, q.x + 0.25, q.y, q.z + 0.25);
      return !StructureProbe.canOccupy(z, below);
   }

   private static boolean canSqueeze(Zombie z) {
      LivingEntity target = z.getTarget();
      return z.isAlive()
         && (Boolean)ZombiePursuitConfig.ENABLE_MOD.get()
         && (z.getType() == EntityType.ZOMBIE || z.getType() == EntityType.HUSK)
         && !z.isBaby()
         && target != null
         && target.isAlive()
         && (!(target instanceof Player p) || !p.isSpectator() && !p.isCreative())
         && ZombiePursuitEvents.isChasing(z)
         && !z.isInWaterOrBubble()
         && !z.isPassenger()
         && !ZombieClimbing.isClimbing(z)
         && !ZombieLedgeGrab.isBusy(z)
         && !ZombieParkour.isJumping(z)
         && ZombieSickness.type(z) == 0;
   }

   private static void serverTick(Zombie z, CompoundTag data) {
      int level = data.getInt("zombie_pursuit.squeeze_level");
      int hold = data.getInt("zombie_pursuit.squeeze_hold");
      if (z.tickCount % 2 == 0) {
         int wanted = 0;
         LivingEntity target = z.getTarget();
         if (canSqueeze(z) && z.onGround() && z.distanceToSqr(target) < 1600.0) {
            Vec3 here = z.position();
            int atHere = levelAt(z, here);
            wanted = atHere >= 4 ? 0 : atHere;
            Vec3 dir = new Vec3(target.getX() - z.getX(), 0.0, target.getZ() - z.getZ());
            if (dir.lengthSqr() > 1.0E-4) {
               dir = dir.normalize();
               double[] wp = null;

               for (double d : new double[]{0.5, 1.1}) {
                  Vec3 ahead = here.add(dir.scale(d));

                  for (double rise : new double[]{0.0, 0.5, 1.0}) {
                     Vec3 q = ahead.add(0.0, rise, 0.0);
                     if (!(rise > 0.0) || hasFloor(z, q)) {
                        int lv = levelAt(z, q);
                        if (lv < 4) {
                           wanted = Math.max(wanted, lv);
                           if (lv > 0) {
                              wp = new double[]{q.x, q.y, q.z};
                           }
                           break;
                        }
                     }
                  }
               }

               if (wp != null) {
                  data.putDouble("zombie_pursuit.squeeze_wp_x", wp[0]);
                  data.putDouble("zombie_pursuit.squeeze_wp_y", wp[1]);
                  data.putDouble("zombie_pursuit.squeeze_wp_z", wp[2]);
                  data.putBoolean("zombie_pursuit.squeeze_wp_set", true);
               } else {
                  data.putBoolean("zombie_pursuit.squeeze_wp_set", false);
               }
            }
         }

         if (wanted >= level && wanted > 0) {
            level = wanted;
            hold = 20;
         } else if (hold > 0) {
            hold -= 2;
         } else {
            level = wanted;
         }

         if (level > 0 && !canSqueeze(z)) {
            level = 0;
            hold = 0;
         }

         data.putInt("zombie_pursuit.squeeze_level", level);
         data.putInt("zombie_pursuit.squeeze_hold", hold);
      }

      int cur = proneTicks(z);
      int next = cur;
      if (level >= 3) {
         next = Math.min(6, cur + 1);
      } else if (cur > 0 && fits(z, z.position(), 1.0F)) {
         next = cur - 1;
      }

      if (next != cur) {
         ZombiePursuitData.synced(z).set(PRONE_TICKS, next);
      }

      int duck = duckTicks(z);
      int nextDuck = duck;
      if (level >= 1) {
         nextDuck = Math.min(6, duck + 1);
      } else if (duck > 0 && !HuskCrawl.isLow(z) && next == 0 && fits(z, z.position(), 1.95F)) {
         nextDuck = duck - 1;
      }

      if (nextDuck != duck) {
         ZombiePursuitData.synced(z).set(DUCK_TICKS, nextDuck);
      }

      int pose = proneTicks(z) >= 3 ? 3 : (HuskCrawl.isLow(z) ? 2 : (duckTicks(z) >= 3 ? 1 : 0));
      applySlow(z, data, pose);
      if (level >= 1) {
         LivingEntity targetx = z.getTarget();
         if (targetx != null) {
            if (data.getBoolean("zombie_pursuit.squeeze_wp_set")) {
               z.getMoveControl()
                  .setWantedPosition(
                     data.getDouble("zombie_pursuit.squeeze_wp_x"),
                     data.getDouble("zombie_pursuit.squeeze_wp_y"),
                     data.getDouble("zombie_pursuit.squeeze_wp_z"),
                     1.0
                  );
            } else {
               z.getMoveControl().setWantedPosition(targetx.getX(), targetx.getY(), targetx.getZ(), 1.0);
            }

            z.getLookControl().setLookAt(targetx, 30.0F, 30.0F);
         }
      }
   }

   private static void applySlow(Zombie z, CompoundTag data, int pose) {
      if (data.getInt("zombie_pursuit.squeeze_speed_level") != pose) {
         AttributeInstance speed = z.getAttribute(Attributes.MOVEMENT_SPEED);
         if (speed != null) {
            speed.removeModifier(SPEED_ID);
            if (pose > 0) {
               speed.addTransientModifier(new AttributeModifier(SPEED_ID, SLOW[pose], Operation.ADD_MULTIPLIED_TOTAL));
            }

            data.putInt("zombie_pursuit.squeeze_speed_level", pose);
         }
      }
   }
}
