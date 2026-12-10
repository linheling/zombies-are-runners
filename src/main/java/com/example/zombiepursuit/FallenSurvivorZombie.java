package com.example.zombiepursuit;

import java.util.EnumSet;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.Goal.Flag;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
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
public final class FallenSurvivorZombie {
   private static final String FALLEN_KEY = "zombie_pursuit.fallen_survivor";
   private static final String FALLEN_HP_APPLIED = "zombie_pursuit.fallen_hp";
   private static final ResourceLocation PIPE_BOMB_ITEM = ResourceLocation.fromNamespaceAndPath("left_for_throwables", "pipe_bomb");
   private static final ResourceLocation MOLOTOV_ITEM = ResourceLocation.fromNamespaceAndPath("left_for_throwables", "molotov");
   private static final int AGGRO_FORGET_TICKS = 40;
   private static final double SAFE_DISTANCE_SQ = 144.0;
   public static final ZombieChannel<Boolean> FALLEN_DATA = ZombieChannel.flag("FALLEN_DATA");
   private static final Map<UUID, FallenSurvivorZombie.FearState> STATES = new ConcurrentHashMap<>();

   private FallenSurvivorZombie() {
   }

   public static boolean isRegularZombie(Zombie zombie) {
      return zombie.getType() == EntityType.ZOMBIE;
   }

   public static boolean isFallen(Zombie zombie) {
      if (!isRegularZombie(zombie)) {
         return false;
      } else {
         ensureData(zombie);
         return ZombiePursuitData.synced(zombie).get(FALLEN_DATA) ? true : ZombiePursuitData.of(zombie).getBoolean("zombie_pursuit.fallen_survivor");
      }
   }

   public static boolean isFleeing(Zombie zombie) {
      if (!isRegularZombie(zombie)) {
         return false;
      } else {
         FallenSurvivorZombie.FearState state = STATES.get(zombie.getUUID());
         return state != null && state.mode == FallenSurvivorZombie.Mode.FLEE;
      }
   }

   public static void setFallen(Zombie zombie, boolean fallen) {
      if (isRegularZombie(zombie)) {
         ensureData(zombie);
         if (fallen) {
            if (RiotZombie.isRiot(zombie)) {
               RiotZombie.setRiot(zombie, false);
            }

            if (CedaZombie.isCeda(zombie)) {
               CedaZombie.setCeda(zombie, false);
            }

            if (ClownZombie.isClown(zombie)) {
               ClownZombie.setClown(zombie, false);
            }

            if (WorkerZombie.isWorker(zombie)) {
               WorkerZombie.setWorker(zombie, false);
            }
         }

         ZombiePursuitData.synced(zombie).set(FALLEN_DATA, fallen);
         ZombiePursuitData.of(zombie).putBoolean("zombie_pursuit.fallen_survivor", fallen);
         if (fallen) {
            applyStats(zombie);
            ensureGoal(zombie);
         }
      }
   }

   public static void ensureData(Zombie zombie) {
      ZombiePursuitData.Sync data = ZombiePursuitData.synced(zombie);
      if (!data.hasItem(FALLEN_DATA)) {
         data.define(FALLEN_DATA, false);
      }
   }

   private static void applyStats(Zombie zombie) {
      CompoundTag tag = ZombiePursuitData.of(zombie);
      if (!tag.getBoolean("zombie_pursuit.fallen_hp")) {
         AttributeInstance maxHealth = zombie.getAttribute(Attributes.MAX_HEALTH);
         if (maxHealth != null) {
            maxHealth.setBaseValue(maxHealth.getBaseValue() * (Double)ZombiePursuitConfig.FALLEN_SURVIVOR_HEALTH_MULTIPLIER.get());
            zombie.setHealth(zombie.getMaxHealth());
         }

         tag.putBoolean("zombie_pursuit.fallen_hp", true);
         zombie.clearFire();
         zombie.setRemainingFireTicks(0);
      }
   }

   private static void ensureGoal(Zombie zombie) {
      if (!zombie.level().isClientSide()) {
         boolean present = zombie.goalSelector.getAvailableGoals().stream().anyMatch(wrapped -> wrapped.getGoal() instanceof FallenSurvivorZombie.FleeGoal);
         if (!present) {
            zombie.goalSelector.addGoal(1, new FallenSurvivorZombie.FleeGoal(zombie));
         }
      }
   }

   private static boolean isValidThreat(LivingEntity entity) {
      if (entity instanceof Player player && player.isAlive() && !player.isRemoved() && !player.isSpectator() && !player.isCreative()) {
         return true;
      }

      return false;
   }

   @SubscribeEvent
   public static void onEntityJoin(EntityJoinLevelEvent event) {
      if (event.getEntity() instanceof Zombie zombie && isRegularZombie(zombie)) {
         ensureData(zombie);
         boolean fromNbt = ZombiePursuitData.of(zombie).getBoolean("zombie_pursuit.fallen_survivor");
         if ((Boolean)ZombiePursuitData.synced(zombie).get(FALLEN_DATA) != fromNbt) {
            ZombiePursuitData.synced(zombie).set(FALLEN_DATA, fromNbt);
         }

         if (fromNbt && !zombie.level().isClientSide()) {
            applyStats(zombie);
            ensureGoal(zombie);
         }

         return;
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onFinalizeSpawn(FinalizeSpawnEvent event) {
      if (!(event.getEntity() instanceof Zombie zombie) || !isRegularZombie(zombie)) {
         return;
      }

      if (!zombie.level().isClientSide()) {
         if ((Boolean)ZombiePursuitConfig.ENABLE_FALLEN_SURVIVOR.get()) {
            CompoundTag state = ZombiePursuitData.of(zombie);
            if (state.contains("zombie_pursuit.fallen_survivor")) {
               setFallen(zombie, state.getBoolean("zombie_pursuit.fallen_survivor"));
            } else if (!RiotZombie.isRiot(zombie) && !CedaZombie.isCeda(zombie) && !ClownZombie.isClown(zombie) && !WorkerZombie.isWorker(zombie)) {
               boolean fallen = zombie.getRandom().nextDouble() < (Double)ZombiePursuitConfig.FALLEN_SURVIVOR_SPAWN_CHANCE.get();
               setFallen(zombie, fallen);
            }
         }
      }
   }

   @SubscribeEvent
   public static void onLeave(EntityLeaveLevelEvent event) {
      if (event.getEntity() instanceof Zombie) {
         STATES.remove(event.getEntity().getUUID());
      }
   }

   @SubscribeEvent
   public static void onAttack(LivingIncomingDamageEvent event) {
      if (event.getEntity() instanceof Zombie zombie && isFallen(zombie)) {
         DamageSource source = event.getSource();
         if (source.is(DamageTypeTags.IS_FIRE)) {
            event.setCanceled(true);
            zombie.clearFire();
         }

         return;
      }
   }

   @SubscribeEvent
   public static void onDrops(LivingDropsEvent event) {
      if (event.getEntity() instanceof Zombie zombie && !zombie.level().isClientSide() && isFallen(zombie)) {
         addDrop(event, zombie, PIPE_BOMB_ITEM);
         addDrop(event, zombie, MOLOTOV_ITEM);
         return;
      }
   }

   private static void addDrop(LivingDropsEvent event, Zombie zombie, ResourceLocation id) {
      if (BuiltInRegistries.ITEM.containsKey(id)) {
         Item item = (Item)BuiltInRegistries.ITEM.get(id);
         if (item != null) {
            event.getDrops().add(new ItemEntity(zombie.level(), zombie.getX(), zombie.getY(), zombie.getZ(), new ItemStack(item, 1)));
         }
      }
   }

   @SubscribeEvent
   public static void onTick(EntityTickEvent.Post event) {
      if (event.getEntity() instanceof Zombie zombie && !zombie.level().isClientSide() && zombie.isAlive() && isFallen(zombie)) {
         if (zombie.isOnFire() || zombie.getRemainingFireTicks() > 0) {
            zombie.clearFire();
            zombie.setRemainingFireTicks(0);
         }

         if (!(Boolean)ZombiePursuitConfig.ENABLE_MOD.get()) {
            STATES.remove(zombie.getUUID());
            return;
         }

         FallenSurvivorZombie.FearState state = STATES.computeIfAbsent(zombie.getUUID(), id -> new FallenSurvivorZombie.FearState());
         LivingEntity target = zombie.getTarget();
         switch (state.mode) {
            case NONE:
               if (isValidThreat(target)) {
                  state.threat = target;
                  state.aggroLostTicks = 0;
                  if (zombie.getRandom().nextDouble() < (Double)ZombiePursuitConfig.FALLEN_SURVIVOR_AGGRESSIVE_CHANCE.get()) {
                     state.mode = FallenSurvivorZombie.Mode.AGGRO;
                  } else {
                     startFlee(zombie, state, target);
                  }
               }
               break;
            case AGGRO:
               if (isValidThreat(target)) {
                  state.threat = target;
                  state.aggroLostTicks = 0;
               } else if (++state.aggroLostTicks >= 40) {
                  state.mode = FallenSurvivorZombie.Mode.NONE;
                  state.threat = null;
                  state.aggroLostTicks = 0;
               }
               break;
            case FLEE:
               tickFlee(zombie, state);
         }

         return;
      }
   }

   private static void startFlee(Zombie zombie, FallenSurvivorZombie.FearState state, LivingEntity threat) {
      state.mode = FallenSurvivorZombie.Mode.FLEE;
      state.threat = threat;
      state.fleeTicks = 0;
      state.noSightTicks = 0;
      zombie.setTarget(null);
      zombie.setAggressive(false);
      zombie.getNavigation().stop();
   }

   private static void tickFlee(Zombie zombie, FallenSurvivorZombie.FearState state) {
      LivingEntity threat = state.threat;
      if (isValidThreat(threat) && threat.level() == zombie.level()) {
         if (zombie.getTarget() != null && zombie.getTarget() != state.decoy) {
            zombie.setTarget(null);
         }

         state.fleeTicks++;
         double distSq = zombie.distanceToSqr(threat);
         if (state.fleeTicks % 5 == 0) {
            if (zombie.hasLineOfSight(threat)) {
               state.noSightTicks = 0;
            } else {
               state.noSightTicks += 5;
            }
         }

         double giveUp = (Double)ZombiePursuitConfig.FALLEN_SURVIVOR_FLEE_GIVE_UP_DISTANCE.get();
         boolean tooFar = distSq > giveUp * giveUp;
         boolean lostSight = state.noSightTicks >= (Integer)ZombiePursuitConfig.FALLEN_SURVIVOR_LOSE_SIGHT_TICKS.get() && distSq > 144.0;
         if (tooFar || lostSight) {
            endFlee(zombie, state);
         }
      } else {
         endFlee(zombie, state);
      }
   }

   private static void endFlee(Zombie zombie, FallenSurvivorZombie.FearState state) {
      state.mode = FallenSurvivorZombie.Mode.NONE;
      state.threat = null;
      state.fleeTicks = 0;
      state.noSightTicks = 0;
      zombie.getNavigation().stop();
   }

   @SubscribeEvent(
      priority = EventPriority.HIGH
   )
   public static void onChangeTarget(LivingChangeTargetEvent event) {
      if (event.getNewAboutToBeSetTarget() != null && event.getEntity() instanceof Zombie zombie && !zombie.level().isClientSide() && isRegularZombie(zombie)) {
         FallenSurvivorZombie.FearState state = STATES.get(zombie.getUUID());
         if (state != null && state.mode == FallenSurvivorZombie.Mode.FLEE && !state.windowOpen) {
            event.setCanceled(true);
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGH
   )
   public static void openFleeWindow(EntityTickEvent.Post event) {
      if (event.getEntity() instanceof Zombie zombie && !zombie.level().isClientSide() && zombie.isAlive() && isRegularZombie(zombie)) {
         FallenSurvivorZombie.FearState state = STATES.get(zombie.getUUID());
         if (state != null && state.mode == FallenSurvivorZombie.Mode.FLEE && state.threat != null) {
            if ((Boolean)ZombiePursuitConfig.ENABLE_MOD.get() && isFallen(zombie)) {
               if (state.decoy == null || state.decoy.level() != zombie.level()) {
                  state.decoy = (ArmorStand)EntityType.ARMOR_STAND.create(zombie.level());
                  if (state.decoy == null) {
                     return;
                  }
               }

               Vec3 dir = fleeDirection(zombie, state);
               state.decoy.setPos(zombie.getX() + dir.x * 10.0, zombie.getY() + 4.0, zombie.getZ() + dir.z * 10.0);
               state.windowOpen = true;
               ZombiePursuitEvents.setChasingPublic(zombie, true);
               zombie.setTarget(state.decoy);
               return;
            }

            return;
         }

         return;
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOW
   )
   public static void closeFleeWindow(EntityTickEvent.Post event) {
      if (event.getEntity() instanceof Zombie zombie && !zombie.level().isClientSide()) {
         FallenSurvivorZombie.FearState state = STATES.get(zombie.getUUID());
         if (state != null && state.windowOpen) {
            state.windowOpen = false;
            if (state.decoy != null && zombie.getTarget() == state.decoy) {
               zombie.setTarget(null);
            }

            return;
         }

         return;
      }
   }

   private static Vec3 fleeDirection(Zombie zombie, FallenSurvivorZombie.FearState state) {
      PathNavigation navigation = zombie.getNavigation();
      BlockPos end = navigation.getTargetPos();
      if (end != null && !navigation.isDone()) {
         double dx = (double)end.getX() + 0.5 - zombie.getX();
         double dz = (double)end.getZ() + 0.5 - zombie.getZ();
         double len = Math.sqrt(dx * dx + dz * dz);
         if (len > 1.5) {
            return new Vec3(dx / len, 0.0, dz / len);
         }
      }

      LivingEntity threat = state.threat;
      if (threat != null) {
         double dx = zombie.getX() - threat.getX();
         double dz = zombie.getZ() - threat.getZ();
         double len = Math.sqrt(dx * dx + dz * dz);
         if (len > 0.001) {
            return new Vec3(dx / len, 0.0, dz / len);
         }
      }

      float yaw = zombie.getYRot() * (float) (Math.PI / 180.0);
      return new Vec3(-Math.sin((double)yaw), 0.0, Math.cos((double)yaw));
   }

   @SubscribeEvent(
      priority = EventPriority.LOW
   )
   public static void onHurt(LivingDamageEvent.Pre event) {
      if (event.getEntity() instanceof Zombie zombie && !zombie.level().isClientSide() && !(event.getNewDamage() <= 0.0F) && isFallen(zombie)) {
         FallenSurvivorZombie.FearState state = STATES.get(zombie.getUUID());
         if (state == null) {
            return;
         }

         Entity attacker = event.getSource().getEntity();
         LivingEntity attackingPlayer = isValidThreat(attacker instanceof LivingEntity le ? le : null) ? (LivingEntity)attacker : null;
         if (state.mode == FallenSurvivorZombie.Mode.AGGRO) {
            LivingEntity threat = attackingPlayer != null ? attackingPlayer : state.threat;
            if (isValidThreat(threat)) {
               startFlee(zombie, state, threat);
            }
         } else if (state.mode == FallenSurvivorZombie.Mode.FLEE && attackingPlayer != null) {
            state.threat = attackingPlayer;
         }

         return;
      }
   }

   private static final class FearState {
      FallenSurvivorZombie.Mode mode = FallenSurvivorZombie.Mode.NONE;
      LivingEntity threat;
      int fleeTicks;
      int noSightTicks;
      int aggroLostTicks;
      ArmorStand decoy;
      boolean windowOpen;
   }

   private static final class FleeGoal extends Goal {
      private final Zombie zombie;
      private int repathCooldown;

      private FleeGoal(Zombie zombie) {
         this.zombie = zombie;
         this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
      }

      private LivingEntity threat() {
         FallenSurvivorZombie.FearState state = FallenSurvivorZombie.STATES.get(this.zombie.getUUID());
         return state != null && state.mode == FallenSurvivorZombie.Mode.FLEE ? state.threat : null;
      }

      public boolean canUse() {
         return this.zombie.isAlive() && this.threat() != null;
      }

      public boolean canContinueToUse() {
         return this.canUse();
      }

      public boolean requiresUpdateEveryTick() {
         return true;
      }

      public void start() {
         this.repathCooldown = 0;
      }

      public void stop() {
         this.zombie.getNavigation().stop();
      }

      public void tick() {
         LivingEntity threat = this.threat();
         if (threat != null) {
            if (!ZombieClimbing.isClimbing(this.zombie) && !ZombieLedgeGrab.isBusy(this.zombie) && !ZombieParkour.isJumping(this.zombie)) {
               PathNavigation navigation = this.zombie.getNavigation();
               if (--this.repathCooldown <= 0 || navigation.isDone()) {
                  // One round is up to five full searches (four random candidates plus the fallback), so the gate
                  // matters more here than anywhere else: a survivor in a dead end used to restart the round the
                  // moment the empty path walked out, and a round that finds nothing now backs off as well.
                  if (ZombiePathfinding.claimAttempt(this.zombie, 10)) {
                     this.repathCooldown = 10;
                     if (!this.runAwayFrom(threat, navigation)) {
                        ZombiePathfinding.noteFailure(this.zombie, 30);
                     }
                  }
               }
            }
         }
      }

      private double fleeSpeedModifier() {
         double calm = (Double)ZombiePursuitConfig.CALM_SPEED.get();
         double chase = (Double)ZombiePursuitConfig.CHASE_SPEED.get();
         return Math.max(1.0, chase / calm) * (Double)ZombiePursuitConfig.FALLEN_SURVIVOR_FLEE_SPEED_MULTIPLIER.get();
      }

      private boolean runAwayFrom(LivingEntity threat, PathNavigation navigation) {
         double speed = this.fleeSpeedModifier();
         double currentDistSq = threat.distanceToSqr(this.zombie);

         for (int attempt = 0; attempt < 4; attempt++) {
            Vec3 pos = DefaultRandomPos.getPosAway(this.zombie, 20, 8, threat.position());
            if (pos != null && !(threat.distanceToSqr(pos.x, pos.y, pos.z) < currentDistSq)) {
               Path path = navigation.createPath(pos.x, pos.y, pos.z, 0);
               if (path != null && navigation.moveTo(path, speed)) {
                  return true;
               }
            }
         }

         Vec3 away = this.zombie.position().subtract(threat.position());
         away = new Vec3(away.x, 0.0, away.z);
         if (away.lengthSqr() < 1.0E-4) {
            double angle = this.zombie.getRandom().nextDouble() * Math.PI * 2.0;
            away = new Vec3(Math.cos(angle), 0.0, Math.sin(angle));
         }

         away = away.normalize().scale(12.0);
         Path path = navigation.createPath(this.zombie.getX() + away.x, this.zombie.getY(), this.zombie.getZ() + away.z, 0);
         if (path != null) {
            navigation.moveTo(path, speed);
            return true;
         }

         this.zombie.getMoveControl().setWantedPosition(this.zombie.getX() + away.x, this.zombie.getY(), this.zombie.getZ() + away.z, speed);
         return false;
      }
   }

   private static enum Mode {
      NONE,
      AGGRO,
      FLEE;
   }
}
