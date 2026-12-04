package com.example.zombiepursuit;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;
import net.minecraft.core.registries.BuiltInRegistries;

@EventBusSubscriber(
   modid = "zombies_are_runners",
   bus = EventBusSubscriber.Bus.GAME
)
public final class LureImmunity {
   private static final String THROWABLES = "left_for_throwables";
   private static final ResourceLocation PIPE_BOMB_ID = ResourceLocation.fromNamespaceAndPath("left_for_throwables", "pipe_bomb");
   private static final ResourceLocation BILE_EFFECT_ID = ResourceLocation.fromNamespaceAndPath("left_for_throwables", "bile_splatted");
   private static final String BILE_CLOUD_MARKER = "left_for_throwables:bile_lure";
   private static final String BILE_GOAL_CLASS = "com.skeletronchic.weapons_and_death.ai.BilePriorityTargetGoal";
   private static final double BOMB_RANGE = 30.0;
   private static final double CLOUD_RANGE = 20.0;
   private static final int SCAN_INTERVAL = 4;
   private static final Map<UUID, LureImmunity.LureState> STATES = new ConcurrentHashMap<>();

   private LureImmunity() {
   }

   public static boolean isImmune(Zombie zombie) {
      return JimmyGibbsZombie.isJimmy(zombie) || FallenSurvivorZombie.isFallen(zombie);
   }

   @SubscribeEvent
   public static void onLeave(EntityLeaveLevelEvent event) {
      if (event.getEntity() instanceof Zombie) {
         STATES.remove(event.getEntity().getUUID());
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void beforeThrowables(EntityTickEvent.Post event) {
      if (event.getEntity() instanceof Zombie zombie && !zombie.level().isClientSide() && zombie.isAlive() && isImmune(zombie)) {
         LureImmunity.LureState state = STATES.computeIfAbsent(zombie.getUUID(), id -> new LureImmunity.LureState());
         state.savedTarget = zombie.getTarget();
         if (zombie.tickCount - state.lastScanTick >= 4) {
            state.lastScanTick = zombie.tickCount;
            state.lureNearby = findLure(zombie) != null;
         }

         if (zombie.tickCount % 10 == 0) {
            removeBileGoal(zombie);
         }

         return;
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOW
   )
   public static void afterThrowables(EntityTickEvent.Post event) {
      if (event.getEntity() instanceof Zombie zombie && !zombie.level().isClientSide() && zombie.isAlive() && isImmune(zombie)) {
         LureImmunity.LureState state = STATES.get(zombie.getUUID());
         if (state == null) {
            return;
         }

         LivingEntity saved = state.savedTarget;
         state.savedTarget = null;
         LivingEntity current = zombie.getTarget();
         boolean overridden = false;
         if (current != saved) {
            if (current != null && hasBile(current)) {
               zombie.setTarget(saved != null && saved.isAlive() ? saved : null);
               overridden = true;
            } else if (current == null && saved != null && saved.isAlive() && state.lureNearby) {
               zombie.setTarget(saved);
               overridden = true;
            }
         }

         if (!state.lureNearby && !overridden) {
            return;
         }

         Entity lure = state.lureNearby ? findLure(zombie) : null;
         PathNavigation navigation = zombie.getNavigation();
         if (lure != null && !navigation.isDone()) {
            BlockPos pathEnd = navigation.getTargetPos();
            if (pathEnd != null && pathEnd.distSqr(lure.blockPosition()) <= 9.0) {
               navigation.stop();
               LivingEntity target = zombie.getTarget();
               if (target != null && target.isAlive()) {
                  navigation.moveTo(target, 1.0);
               }
            }
         }

         return;
      }
   }

   private static boolean hasBile(LivingEntity entity) {
      if (!BuiltInRegistries.MOB_EFFECT.containsKey(BILE_EFFECT_ID)) {
         return false;
      } else {
         MobEffect effect = (MobEffect)BuiltInRegistries.MOB_EFFECT.get(BILE_EFFECT_ID);
         return effect != null && entity.hasEffect(net.minecraft.core.Holder.direct(effect));
      }
   }

   private static Entity findLure(Zombie zombie) {
      Entity best = null;
      double bestDist = Double.MAX_VALUE;
      AABB box = zombie.getBoundingBox().inflate(30.0);

      for (Entity entity : zombie.level()
         .getEntities(
            zombie,
            box,
            entityx -> {
               if (!entityx.isAlive()) {
                  return false;
               } else {
                  return entityx instanceof AreaEffectCloud cloud
                     ? ZombiePursuitData.of(cloud).getBoolean("left_for_throwables:bile_lure") && cloud.distanceToSqr(zombie) <= 400.0
                     : BuiltInRegistries.ENTITY_TYPE.getKey(entityx.getType()) != null
                        && PIPE_BOMB_ID.equals(BuiltInRegistries.ENTITY_TYPE.getKey(entityx.getType()))
                        && entityx.distanceToSqr(zombie) <= 900.0;
               }
            }
         )) {
         double dist = entity.distanceToSqr(zombie);
         if (dist < bestDist) {
            bestDist = dist;
            best = entity;
         }
      }

      return best;
   }

   private static void removeBileGoal(Zombie zombie) {
      List<Goal> toRemove = new ArrayList<>();
      zombie.targetSelector.getAvailableGoals().forEach(wrapped -> {
         if ("com.skeletronchic.weapons_and_death.ai.BilePriorityTargetGoal".equals(wrapped.getGoal().getClass().getName())) {
            toRemove.add(wrapped.getGoal());
         }
      });
      toRemove.forEach(zombie.targetSelector::removeGoal);
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onJoin(EntityJoinLevelEvent event) {
      if (event.getEntity() instanceof Zombie zombie && !zombie.level().isClientSide() && isImmune(zombie)) {
         removeBileGoal(zombie);
      }
   }

   private static final class LureState {
      LivingEntity savedTarget;
      boolean lureNearby;
      int lastScanTick = -100;
   }
}
