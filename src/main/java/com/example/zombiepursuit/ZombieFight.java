package com.example.zombiepursuit;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "zombies_are_runners",
   bus = EventBusSubscriber.Bus.GAME
)
public final class ZombieFight {
   private static final String END_KEY = "zombie_pursuit.fight_end";
   private static final String PARTNER_KEY = "zombie_pursuit.fight_partner";
   private static final String COOLDOWN_KEY = "zombie_pursuit.fight_cd";
   private static final double PARTNER_RANGE = 6.5;
   private static final double MAX_SEPARATION = 14.0;

   private ZombieFight() {
   }

   public static boolean isFighting(Zombie zombie) {
      return zombie.getTarget() instanceof Zombie && ZombiePursuitData.of(zombie).getLong("zombie_pursuit.fight_end") > zombie.level().getGameTime();
   }

   public static double speed() {
      return Math.min((Double)ZombiePursuitConfig.CALM_SPEED.get() * 3.0, (Double)ZombiePursuitConfig.CHASE_SPEED.get());
   }

   private static boolean enabled() {
      return (Boolean)ZombiePursuitConfig.ENABLE_MOD.get() && (Boolean)ZombiePursuitConfig.ENABLE_ZOMBIE_FIGHTS.get();
   }

   private static boolean isIdle(Zombie z) {
      return z.isAlive()
         && !z.isNoAi()
         && z.getTarget() == null
         && z.onGround()
         && !z.isInWaterOrBubble()
         && !z.isPassenger()
         && !z.isVehicle()
         && !z.isOnFire()
         && !ZombieSickness.isFrozen(z)
         && !ZombiePursuitEvents.isChasing(z)
         && !ZombieClimbing.isClimbing(z)
         && !ZombieLedgeGrab.isBusy(z)
         && !ZombieParkour.isJumping(z)
         && !FallenSurvivorZombie.isFallen(z)
         && !FallenSurvivorZombie.isFleeing(z)
         && !ClownZombie.isAttracted(z)
         && !DiscHorde.isLured(z)
         && !ZombiePursuitData.of(z).hasUUID("zombie_pursuit.fight_partner")
         && z.level().getGameTime() >= ZombiePursuitData.of(z).getLong("zombie_pursuit.fight_cd");
   }

   private static Player visiblePlayer(Zombie z) {
      double dist = (Double)ZombiePursuitConfig.FIGHT_PLAYER_NOTICE_DISTANCE.get();
      Player player = z.level().getNearestPlayer(z, dist);
      return player != null && player.isAlive() && z.getSensing().hasLineOfSight(player) ? player : null;
   }

   @SubscribeEvent
   public static void onTick(EntityTickEvent.Post event) {
      if (event.getEntity() instanceof Zombie zombie && !zombie.level().isClientSide() && zombie.level() instanceof ServerLevel level && zombie.isAlive()) {
         CompoundTag data = ZombiePursuitData.of(zombie);
         if (data.hasUUID("zombie_pursuit.fight_partner")) {
            tickFight(zombie, level, data);
            return;
         }

         if (enabled() && (zombie.tickCount + zombie.getId()) % 20 == 0) {
            maybeStart(zombie, level);
            return;
         }

         return;
      }
   }

   private static void maybeStart(Zombie z, ServerLevel level) {
      if (isIdle(z)) {
         if (z.getRandom().nextInt((Integer)ZombiePursuitConfig.FIGHT_INTERVAL_SECONDS.get()) == 0) {
            if (visiblePlayer(z) == null) {
               List<Zombie> near = level.getEntitiesOfClass(
                  Zombie.class, z.getBoundingBox().inflate(6.5, 2.0, 6.5), o -> o != z && isIdle(o) && z.getSensing().hasLineOfSight(o) && z.distanceToSqr(o) > 2.25
               );
               if (!near.isEmpty()) {
                  Zombie partner = near.stream().min(Comparator.comparingDouble(z::distanceToSqr)).get();
                  if (visiblePlayer(partner) == null) {
                     long end = level.getGameTime()
                        + (long)((double)((Integer)ZombiePursuitConfig.FIGHT_DURATION_SECONDS.get() * 20) * (0.6 + 0.4 * z.getRandom().nextDouble()));
                     link(z, partner, end);
                     link(partner, z, end);
                  }
               }
            }
         }
      }
   }

   private static void link(Zombie z, Zombie other, long end) {
      CompoundTag data = ZombiePursuitData.of(z);
      data.putUUID("zombie_pursuit.fight_partner", other.getUUID());
      data.putLong("zombie_pursuit.fight_end", end);
      z.setTarget(other);
   }

   private static void tickFight(Zombie z, ServerLevel level, CompoundTag data) {
      Zombie var10000;
      label50: {
         UUID id = data.getUUID("zombie_pursuit.fight_partner");
         if (level.getEntity(id) instanceof Zombie pz && pz.isAlive()) {
            var10000 = pz;
            break label50;
         }

         var10000 = null;
      }

      Zombie partner = var10000;
      long now = level.getGameTime();
      Player noticed = enabled() ? visiblePlayer(z) : null;
      boolean stop = !enabled()
         || partner == null
         || now >= data.getLong("zombie_pursuit.fight_end")
         || z.getTarget() != partner
         || z.getHealth() < z.getMaxHealth() * 0.5F
         || z.distanceToSqr(partner) > 196.0
         || noticed != null;
      if (!stop) {
         z.setAggressive(true);
         z.getLookControl().setLookAt(partner, 30.0F, 30.0F);
      } else {
         endFight(z);
         if (partner != null) {
            endFight(partner);
         }

         if (noticed != null && z.canAttack(noticed)) {
            z.setTarget(noticed);
         }
      }
   }

   private static void endFight(Zombie z) {
      CompoundTag data = ZombiePursuitData.of(z);
      data.remove("zombie_pursuit.fight_partner");
      data.remove("zombie_pursuit.fight_end");
      data.putLong("zombie_pursuit.fight_cd", z.level().getGameTime() + (long)((Integer)ZombiePursuitConfig.FIGHT_INTERVAL_SECONDS.get()).intValue() * 10L);
      if (z.getTarget() instanceof Zombie) {
         List<WrappedGoal> running = z.targetSelector.getAvailableGoals().stream().filter(net.minecraft.world.entity.ai.goal.WrappedGoal::isRunning).toList();
         running.forEach(WrappedGoal::stop);
         z.setTarget(null);
         z.getNavigation().stop();
         z.setAggressive(false);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onChangeTarget(LivingChangeTargetEvent event) {
      if (event.getEntity() instanceof Zombie zombie && !zombie.level().isClientSide() && event.getNewAboutToBeSetTarget() instanceof Zombie newTarget) {
         CompoundTag data = ZombiePursuitData.of(zombie);
         boolean partners = data.hasUUID("zombie_pursuit.fight_partner") && data.getUUID("zombie_pursuit.fight_partner").equals(newTarget.getUUID());
         if (!partners) {
            event.setCanceled(true);
         }

         return;
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onKnockBack(LivingKnockBackEvent event) {
      if (event.getEntity() instanceof Zombie victim && !victim.level().isClientSide()) {
         CompoundTag data = ZombiePursuitData.of(victim);
         if (!data.hasUUID("zombie_pursuit.fight_partner")) {
            return;
         }

         if (victim.getLastHurtByMob() instanceof Zombie attacker && attacker.getUUID().equals(data.getUUID("zombie_pursuit.fight_partner"))) {
            event.setCanceled(true);
         }

         return;
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGH
   )
   public static void onHurt(LivingDamageEvent.Pre event) {
      if (event.getEntity() instanceof Zombie victim && event.getSource().getEntity() instanceof Zombie attacker) {
         CompoundTag data = ZombiePursuitData.of(victim);
         if (data.hasUUID("zombie_pursuit.fight_partner") && attacker.getUUID().equals(data.getUUID("zombie_pursuit.fight_partner"))) {
            float cap = ((Double)ZombiePursuitConfig.FIGHT_DAMAGE.get()).floatValue();
            float amount = Math.min(event.getNewDamage(), cap);
            amount = Math.min(amount, Math.max(0.0F, victim.getHealth() - 1.0F));
            event.setNewDamage(amount);
            return;
         }

         return;
      }
   }
}
