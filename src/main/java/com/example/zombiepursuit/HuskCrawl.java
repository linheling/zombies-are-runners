package com.example.zombiepursuit;

import net.minecraft.resources.ResourceLocation;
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
import net.minecraft.world.entity.monster.Zombie;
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
public final class HuskCrawl {
   public static final int TRANSITION_TICKS = 6;
   public static final int LOW_THRESHOLD = 3;
   public static final float LOW_HEIGHT = 1.0F;
   public static final float LOW_WIDTH = 0.6F;
   public static final float LOW_EYE_HEIGHT = 0.8F;
   public static final ZombieChannel<Integer> CRAWL_TICKS = ZombieChannel.counter("CRAWL_TICKS");
   private static final ResourceLocation SPEED_ID = ResourceLocation.fromNamespaceAndPath(ZombiePursuitMod.MOD_ID, "husk_crawl_speed");
   private static final int STAND_UP_STEP = 3;
   private static final String WANTED_KEY = "zombie_pursuit.husk_crawl_wanted";
   private static final String APPLIED_LOW_KEY = "zombie_pursuit.husk_crawl_low_applied";
   private static final String PREV_KEY = "zombie_pursuit.husk_crawl_prev";
   private static final String CURR_KEY = "zombie_pursuit.husk_crawl_curr";

   private HuskCrawl() {
   }

   public static boolean isHusk(Zombie zombie) {
      return zombie.getType() == EntityType.HUSK;
   }

   private static boolean hasData(Zombie zombie) {
      ZombiePursuitData.Sync data = ZombiePursuitData.synced(zombie);
      return data != null && data.hasItem(CRAWL_TICKS);
   }

   private static void ensureData(Zombie zombie) {
      ZombiePursuitData.Sync data = ZombiePursuitData.synced(zombie);
      if (!data.hasItem(CRAWL_TICKS)) {
         data.define(CRAWL_TICKS, 0);
      }
   }

   private static int ticks(Zombie zombie) {
      return hasData(zombie) ? (Integer)ZombiePursuitData.synced(zombie).get(CRAWL_TICKS) : 0;
   }

   public static boolean isLow(Zombie zombie) {
      return ticks(zombie) >= 3;
   }

   public static float amount(Zombie zombie, float partialTick) {
      if (!hasData(zombie)) {
         return 0.0F;
      } else {
         // The prev/curr pair is (re)built by the client tick from the synced CRAWL_TICKS counter — on the logical
         // server nothing maintains it, so reading it there silently returns 0 and makes the "not while crawling"
         // guard in ZombieSickness.canBeSick a no-op. Server side uses the raw counter instead.
         float value;
         if (zombie.level().isClientSide()) {
            CompoundTag data = ZombiePursuitData.of(zombie);
            value = Mth.lerp(partialTick, (float)data.getInt(PREV_KEY), (float)data.getInt(CURR_KEY));
         } else {
            value = (float)ticks(zombie);
         }

         float t = Mth.clamp(value / 6.0F, 0.0F, 1.0F);
         return t * t * (3.0F - 2.0F * t);
      }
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
         if (!zombie.level().isClientSide()) {
            serverTick(zombie);
         } else {
            CompoundTag data = ZombiePursuitData.of(zombie);
            data.putInt("zombie_pursuit.husk_crawl_prev", data.getInt("zombie_pursuit.husk_crawl_curr"));
            data.putInt("zombie_pursuit.husk_crawl_curr", ticks(zombie));
         }

         boolean low = ticks(zombie) >= 3;
         CompoundTag data = ZombiePursuitData.of(zombie);
         if (data.getBoolean("zombie_pursuit.husk_crawl_low_applied") != low) {
            data.putBoolean("zombie_pursuit.husk_crawl_low_applied", low);
            zombie.refreshDimensions();
         }
      }
   }

   private static void serverTick(Zombie zombie) {
      CompoundTag data = ZombiePursuitData.of(zombie);
      boolean wasWanted = data.getBoolean("zombie_pursuit.husk_crawl_wanted");
      boolean huskWanted = isHusk(zombie)
         && zombie.isAlive()
         && (Boolean)ZombiePursuitConfig.ENABLE_MOD.get()
         && (Boolean)ZombiePursuitConfig.ENABLE_HUSK_CRAWL.get()
         && shouldCrawl(zombie, wasWanted);
      boolean gapWanted = zombie.isAlive()
         && (Boolean)ZombiePursuitConfig.ENABLE_MOD.get()
         && shouldCrawlThroughGap(zombie);
      boolean wanted = huskWanted
         || gapWanted
         || zombie.isAlive() && (Boolean)ZombiePursuitConfig.ENABLE_MOD.get() && ZombieSqueeze.wantsCrouch(zombie);
      if (wanted != wasWanted) {
         data.putBoolean("zombie_pursuit.husk_crawl_wanted", wanted);
      }

      int current = ticks(zombie);
      int next = current;
      if (wanted) {
         next = Math.min(6, current + 1);
      } else if (current > 0) {
         next = Math.max(0, current - 3);
         if (next < 3 && current >= 3 && !canStandUp(zombie)) {
            next = 3;
         }
      }

      if (next != current) {
         ZombiePursuitData.synced(zombie).set(CRAWL_TICKS, next);
      }

      updateSpeed(zombie, huskWanted && next >= 3);
   }

   private static void updateSpeed(Zombie zombie, boolean fast) {
      AttributeInstance speed = zombie.getAttribute(Attributes.MOVEMENT_SPEED);
      if (speed != null) {
         boolean has = speed.getModifier(SPEED_ID) != null;
         if (fast && !has) {
            speed.addTransientModifier(
               new AttributeModifier(SPEED_ID, (Double)ZombiePursuitConfig.HUSK_CRAWL_SPEED_BONUS.get(), Operation.ADD_MULTIPLIED_TOTAL)
            );
         } else if (!fast && has) {
            speed.removeModifier(SPEED_ID);
         }
      }
   }

   private static boolean shouldCrawl(Zombie zombie, boolean alreadyCrawling) {
      if (!zombie.isInWaterOrBubble()
         && !zombie.isPassenger()
         && !ZombieClimbing.isClimbing(zombie)
         && !ZombieLedgeGrab.isBusy(zombie)
         && !ZombieParkour.isJumping(zombie)
         && ZombiePursuitEvents.isChasing(zombie)) {
         LivingEntity target = zombie.getTarget();
         if (target != null && target.isAlive()) {
            double dx = target.getX() - zombie.getX();
            double dz = target.getZ() - zombie.getZ();
            double distance = Math.sqrt(dx * dx + dz * dz);
            double standUp = (Double)ZombiePursuitConfig.HUSK_STAND_UP_DISTANCE.get();
            return alreadyCrawling ? distance > standUp : zombie.onGround() && distance > standUp + 0.5;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static boolean canStandUp(Zombie zombie) {
      float height = ZombieSqueeze.isDuck(zombie) ? 1.5F : 1.95F;
      AABB standing = EntityDimensions.scalable(0.6F, height).makeBoundingBox(zombie.position());
      return StructureProbe.canOccupy(zombie, standing);
   }

   /**
    * Crouches through low openings. Any zombie does this (not just husks): if the standing box cannot enter the
    * space ahead but the crawl box can, it goes down to {@link #LOW_HEIGHT} and keeps crawling until there is
    * room to stand again.
    *
    * <p>This is what makes a 1 block or 1.5 block high tunnel passable at all — vanilla pathfinding cannot plan
    * one for a 1.95 tall zombie, so the zombie has to shrink first and re-path afterwards.</p>
    */
   private static boolean shouldCrawlThroughGap(Zombie zombie) {
      if (!(Boolean)ZombiePursuitConfig.ENABLE_CRAWL_THROUGH_GAPS.get()) {
         return false;
      }
      if (zombie.isInWaterOrBubble() || zombie.isPassenger() || zombie.isShiftKeyDown()) {
         return false;
      }
      if (ZombieClimbing.isClimbing(zombie) || ZombieLedgeGrab.isBusy(zombie) || ZombieParkour.isJumping(zombie)) {
         return false;
      }

      // Already down: stay down until the standing box fits again, otherwise the zombie would stand up inside
      // the tunnel and get pushed out of it.
      if (ticks(zombie) >= LOW_THRESHOLD) {
         return !canStandUp(zombie);
      }

      if (!zombie.onGround()) {
         return false;
      }
      if (zombie.getTarget() == null && zombie.getNavigation().isDone()) {
         return false;
      }

      Vec3 direction = travelDirection(zombie);
      if (direction == null) {
         return false;
      }

      AABB stand = EntityDimensions.scalable(0.6F, 1.95F).makeBoundingBox(zombie.position());
      AABB crawl = EntityDimensions.scalable(LOW_WIDTH, LOW_HEIGHT).makeBoundingBox(zombie.position());

      for (double step : new double[]{0.55, 0.9}) {
         AABB standAhead = stand.move(direction.x * step, 0.0, direction.z * step);
         AABB crawlAhead = crawl.move(direction.x * step, 0.0, direction.z * step);
         if (!StructureProbe.canOccupy(zombie, standAhead) && StructureProbe.canOccupy(zombie, crawlAhead)) {
            return true;
         }
      }
      return false;
   }

   /** True while the zombie is crawling *and* physically under a low ceiling (used to keep it moving forward). */
   public static boolean isUnderLowCeiling(Zombie zombie) {
      return ticks(zombie) >= LOW_THRESHOLD && !canStandUp(zombie);
   }

   /** Horizontal direction the zombie wants to travel: towards its target, else where it is already moving. */
   private static Vec3 travelDirection(Zombie zombie) {
      LivingEntity target = zombie.getTarget();
      if (target != null && target.isAlive()) {
         Vec3 toTarget = new Vec3(target.getX() - zombie.getX(), 0.0, target.getZ() - zombie.getZ());
         if (toTarget.lengthSqr() > 1.0E-4) {
            return toTarget.normalize();
         }
      }
      Vec3 movement = zombie.getDeltaMovement();
      Vec3 horizontal = new Vec3(movement.x, 0.0, movement.z);
      if (horizontal.lengthSqr() > 1.0E-4) {
         return horizontal.normalize();
      }
      float yaw = zombie.getYRot() * (float) (Math.PI / 180.0);
      return new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw));
   }
}
