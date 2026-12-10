package com.example.zombiepursuit;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.PlayLevelSoundEvent.AtEntity;
import net.neoforged.neoforge.event.PlayLevelSoundEvent.AtPosition;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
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
public final class ZombiePursuitEvents {
   private static final String PHASE_KEY = "zombie_pursuit.phase";
   private static final String PAUSE_TICKS_KEY = "zombie_pursuit.pause_ticks";
   private static final String WAS_BURNING_KEY = "zombie_pursuit.was_burning";
   private static final String MEGA_ALERT_KEY = "zombie_pursuit.mega_alert";
   private static final String BURNING_DIRECTION_X_KEY = "zombie_pursuit.burning_direction_x";
   private static final String BURNING_DIRECTION_Z_KEY = "zombie_pursuit.burning_direction_z";
   private static final String BURNING_DIRECTION_TICKS_KEY = "zombie_pursuit.burning_direction_ticks";
   private static final String BURNING_ARM_KEY = "zombie_pursuit.burning_arm";
   private static final String BURNING_ARM_TICKS_KEY = "zombie_pursuit.burning_arm_ticks";
   private static final int CALM = 0;
   private static final int DETECTION_PAUSE = 1;
   private static final int CHASE = 2;
   private static final int BURNING = 3;
   private static final int DETECTION_PAUSE_TICKS = 20;
   private static final int MEGA_ALERT_ZOMBIE_COUNT = 11;
   private static final double MEGA_ALERT_RADIUS = 30.0;
   private static final int MEGA_ALERT_CHECK_INTERVAL = 15;
   private static final double[] GLASS_CHECK_DISTANCES = new double[]{0.55, 0.95};
   private static final String ATTACK_COOLDOWN_KEY = "zombie_pursuit.atk_cd";
   private static final String DUAL_SWING_KEY = "zombie_pursuit.dual_swing";
   private static final int ATTACK_INTERVAL_MIN = 10;
   private static final int ATTACK_INTERVAL_MAX = 18;
   private static final double SWING_RANGE_SQ = 12.25;
   private static final float FALL_DAMAGE_IMMUNITY_BLOCKS = 10.0F;
   private static final float FALL_DAMAGE_MULTIPLIER = 0.5F;
   private static final float VANILLA_SAFE_FALL_BLOCKS = 3.0F;
   public static final ZombieChannel<Boolean> CHASING_DATA = ZombieChannel.flag("CHASING_DATA");
   private static final String BURNING_STAND_KEY = "zombie_pursuit.burning_stand";

   private ZombiePursuitEvents() {
   }

   @SubscribeEvent
   public static void onEntityJoin(EntityJoinLevelEvent event) {
      if (event.getEntity() instanceof Zombie zombie) {
         ensureChaseData(zombie);
         zombie.setCanBreakDoors((Boolean)ZombiePursuitConfig.ENABLE_DOOR_BREAKING.get());
         if ((Boolean)ZombiePursuitConfig.CLEAR_SPAWN_WEAPONS.get()) {
            clearSpawnWeapons(zombie);
         }
      }
   }

   @SubscribeEvent
   public static void onFinalizeSpawn(FinalizeSpawnEvent event) {
      if (event.getEntity() instanceof Zombie zombie) {
         if ((Boolean)ZombiePursuitConfig.CLEAR_SPAWN_WEAPONS.get()) {
            clearSpawnWeapons(zombie);
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onLivingTick(EntityTickEvent.Post event) {
      if (event.getEntity() instanceof Zombie zombie && !zombie.level().isClientSide()) {
         ensureChaseData(zombie);
         if (!(Boolean)ZombiePursuitConfig.ENABLE_MOD.get()) {
            returnToCalm(zombie);
            return;
         }

         zombie.setCanBreakDoors((Boolean)ZombiePursuitConfig.ENABLE_DOOR_BREAKING.get());
         CompoundTag state = ZombiePursuitData.of(zombie);
         LivingEntity target = zombie.getTarget();
         if (target instanceof Player player && (player.isSpectator() || player.isCreative())) {
            zombie.setTarget(null);
            returnToCalm(zombie);
            zombie.getNavigation().stop();
            stopHorizontalMovement(zombie);
            return;
         }

         if (zombie.isOnFire()) {
            if ((Boolean)ZombiePursuitConfig.ENABLE_BURNING_PANIC.get()) {
               tickBurning(zombie, state);
            } else {
               returnToCalm(zombie);
            }

            return;
         }

         if (state.getBoolean("zombie_pursuit.was_burning")) {
            state.putBoolean("zombie_pursuit.was_burning", false);
            state.remove("zombie_pursuit.burning_direction_x");
            state.remove("zombie_pursuit.burning_direction_z");
            state.remove("zombie_pursuit.burning_direction_ticks");
            state.remove("zombie_pursuit.burning_arm");
            state.remove("zombie_pursuit.burning_arm_ticks");
            state.remove("zombie_pursuit.burning_stand");
            zombie.setXRot(0.0F);
            returnToCalm(zombie);
         }

         if (ZombieFight.isFighting(zombie)) {
            state.putInt("zombie_pursuit.phase", 2);
            tickChase(zombie);
            return;
         }

         if (!(Boolean)ZombiePursuitConfig.ENABLE_CHASING.get()) {
            zombie.setTarget(null);
            returnToCalm(zombie);
            return;
         }

         boolean validTarget = target != null && target.isAlive() && (!(target instanceof Player player) || !player.isSpectator() && !player.isCreative());
         if (!validTarget) {
             // Heard something but cannot see anyone: walk to the noise instead of calming down.
             if (ZombieHearing.tickInvestigation(zombie)) {
                return;
             }

            if (!ClownZombie.isAttracted(zombie) && !DiscHorde.isLured(zombie)) {
               returnToCalm(zombie);
               return;
            }

            return;
         }

         int phase = state.getInt("zombie_pursuit.phase");
         switch (phase) {
            case 1:
               tickDetectionPause(zombie, state);
               break;
            case 2:
               tickChase(zombie);
               FlowFieldSteering.steer(zombie);
               tryBreakGlass(zombie);
               break;
            default:
               beginDetectionPause(zombie, state);
         }

         return;
      }
   }

   @SubscribeEvent
   public static void onPlayerTick(PlayerTickEvent.Post event) {
      if (event.getEntity() instanceof ServerPlayer player
         && (Boolean)ZombiePursuitConfig.ENABLE_MOD.get()
         && (Boolean)ZombiePursuitConfig.ENABLE_MEGA_ALERT.get()
         && !player.isSpectator()
         && !player.isCreative()
         && player.tickCount % 15 == 0) {
         checkMegaMobAlert(player);
      }
   }

   private static void tryBreakGlass(Zombie zombie) {
      Level level = zombie.level();
      if ((Boolean)ZombiePursuitConfig.ENABLE_GLASS_BREAKING.get() && level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
         Vec3 direction = horizontalMovementDirection(zombie);
         if (!(direction.lengthSqr() < 1.0E-4)) {
            int minY = Mth.floor(zombie.getBoundingBox().minY);
            int maxY = Mth.floor(zombie.getBoundingBox().maxY);
            int broken = 0;

            for (int y = minY; y <= maxY && broken < 2; y++) {
               for (double distance : GLASS_CHECK_DISTANCES) {
                  BlockPos pos = BlockPos.containing(
                     zombie.getX() + direction.x * distance, (double)y, zombie.getZ() + direction.z * distance
                  );
                  BlockState blockState = level.getBlockState(pos);
                  if (isGlass(blockState) && level.destroyBlock(pos, true, zombie)) {
                     if (++broken >= 2) {
                        break;
                     }
                  }
               }
            }
         }
      }
   }

   @SubscribeEvent
   public static void onZombieSound(AtEntity atEntity) {
      SoundController.handle(atEntity);
   }

   @SubscribeEvent
   public static void onZombiePositionSound(AtPosition atPosition) {
      SoundController.handlePosition(atPosition);
   }

   @SubscribeEvent
   public static void onZombieFall(LivingFallEvent event) {
      if (event.getEntity() instanceof Zombie && (Boolean)ZombiePursuitConfig.ENABLE_MOD.get()) {
         if (event.getDistance() <= 10.0F) {
            event.setCanceled(true);
         } else {
            event.setDistance(event.getDistance() - 10.0F + 3.0F);
            event.setDamageMultiplier(event.getDamageMultiplier() * 0.5F);
         }
      }
   }

   @SubscribeEvent
   public static void onLivingHurt(LivingDamageEvent.Pre event) {
      if (event.getSource().getEntity() instanceof Husk husk && event.getEntity() instanceof ServerPlayer serverPlayer) {
         ZombiePursuitNetwork.sendSandSplash(serverPlayer, JimmyGibbsZombie.isJimmy(husk));
      }
   }

   private static void beginDetectionPause(Zombie zombie, CompoundTag state) {
      state.putInt("zombie_pursuit.phase", 1);
      state.putInt("zombie_pursuit.pause_ticks", 20);
      setChasing(zombie, false);
      setMovementSpeed(zombie, (Double)ZombiePursuitConfig.CALM_SPEED.get());
      stopHorizontalMovement(zombie);
      playStateSound(zombie, (SoundEvent)ZombiePursuitSounds.ZOMBIE_ALERT.get(), 1.0F, 1.0F);
      SoundController.suppress(zombie);
   }

   private static void tickDetectionPause(Zombie zombie, CompoundTag state) {
      setMovementSpeed(zombie, (Double)ZombiePursuitConfig.CALM_SPEED.get());
      int left = state.getInt("zombie_pursuit.pause_ticks") - 1;
      if (left <= 0) {
         state.putInt("zombie_pursuit.phase", 2);
         state.remove("zombie_pursuit.pause_ticks");
         setChasing(zombie, true);
         setMovementSpeed(zombie, (Double)ZombiePursuitConfig.CHASE_SPEED.get());
         SoundController.chase(zombie);
      } else {
         // The spotted-you pause is scripted movement, so keep the melee goal from searching at all during it and
         // dampen the motion. Clearing the navigation every tick could not prevent the search: the empty
         // navigator ended the goal and its next canUse ran a full A* anyway.
         ZombieActionLock.lock(zombie, 2);
         ClimbShared.hold(zombie);
         zombie.setDeltaMovement(0.0, zombie.getDeltaMovement().y, 0.0);
         state.putInt("zombie_pursuit.pause_ticks", left);
      }
   }

   private static void tickChase(Zombie zombie) {
      PathBudget.update(zombie);
      setChasing(zombie, true);
      setMovementSpeed(zombie, (Double)ZombiePursuitConfig.CHASE_SPEED.get());
      SoundController.chase(zombie);
      if (!ZombieLedgeGrab.isBusy(zombie) && !ZombieClimbing.isClimbing(zombie)) {
         if ((Boolean)ZombiePursuitConfig.ENABLE_MELEE_ATTACKS.get()) {
            tryMeleeSwing(zombie);
         }
      } else {
         zombie.swinging = false;
         zombie.swingTime = 0;
      }
   }

   private static void tryMeleeSwing(Zombie zombie) {
      if (ZombieLedgeGrab.isBusy(zombie)) {
         zombie.swinging = false;
         zombie.swingTime = 0;
      } else {
         LivingEntity target = zombie.getTarget();
         if (target != null && target.isAlive()) {
            if (!(zombie.distanceToSqr(target) > 12.25)) {
               CompoundTag state = ZombiePursuitData.of(zombie);
               int cd = state.getInt("zombie_pursuit.atk_cd");
               if (cd > 0) {
                  state.putInt("zombie_pursuit.atk_cd", cd - 1);
                  int dual = state.getInt("zombie_pursuit.dual_swing");
                  if (dual > 0) {
                     state.putInt("zombie_pursuit.dual_swing", dual - 1);
                  }
               } else {
                  if (zombie instanceof Husk) {
                     state.putInt("zombie_pursuit.dual_swing", 8);
                     zombie.swing(InteractionHand.MAIN_HAND);
                  } else {
                     InteractionHand hand = zombie.getRandom().nextBoolean() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
                     zombie.swing(hand);
                  }

                  int next = 10 + zombie.getRandom().nextInt(9);
                  state.putInt("zombie_pursuit.atk_cd", next);
               }
            }
         }
      }
   }

   public static boolean isDualSwinging(Zombie zombie) {
      return ZombiePursuitData.of(zombie).getInt("zombie_pursuit.dual_swing") > 0 || zombie.swinging;
   }

   private static void returnToCalm(Zombie zombie) {
      PathBudget.release(zombie);
      CompoundTag state = ZombiePursuitData.of(zombie);
      state.putInt("zombie_pursuit.phase", 0);
      state.remove("zombie_pursuit.pause_ticks");
      setChasing(zombie, false);
      setMovementSpeed(zombie, (Double)ZombiePursuitConfig.CALM_SPEED.get());
      SoundController.calm(zombie);
   }

   private static void tickBurning(Zombie zombie, CompoundTag state) {
      state.putInt("zombie_pursuit.phase", 3);
      state.putBoolean("zombie_pursuit.was_burning", true);
      double slow = Math.min((Double)ZombiePursuitConfig.BURNING_SPEED.get(), 0.2) * 0.3;
      setChasing(zombie, false);
      setMovementSpeed(zombie, slow);
      zombie.setTarget(null);
      zombie.getNavigation().stop();
      int ticks = state.getInt("zombie_pursuit.burning_direction_ticks");
      boolean standing = state.getBoolean("zombie_pursuit.burning_stand");
      if (ticks <= 0) {
         standing = !standing;
         state.putBoolean("zombie_pursuit.burning_stand", standing);
         if (standing) {
            state.putInt("zombie_pursuit.burning_direction_ticks", 25 + zombie.getRandom().nextInt(26));
         } else {
            double angle = zombie.getRandom().nextDouble() * Math.PI * 2.0;
            state.putDouble("zombie_pursuit.burning_direction_x", Math.cos(angle));
            state.putDouble("zombie_pursuit.burning_direction_z", Math.sin(angle));
            state.putInt("zombie_pursuit.burning_direction_ticks", 30 + zombie.getRandom().nextInt(31));
         }
      } else {
         state.putInt("zombie_pursuit.burning_direction_ticks", ticks - 1);
      }

      Vec3 motion = zombie.getDeltaMovement();
      if (standing) {
         zombie.setDeltaMovement(motion.x * 0.5, motion.y, motion.z * 0.5);
      } else {
         Vec3 direction = new Vec3(state.getDouble("zombie_pursuit.burning_direction_x"), 0.0, state.getDouble("zombie_pursuit.burning_direction_z"));
         if (direction.lengthSqr() > 1.0E-4) {
            direction = direction.normalize();
            float targetYaw = (float)(Math.atan2(-direction.x, direction.z) * 180.0 / Math.PI);
            float yaw = Mth.approachDegrees(zombie.getYRot(), targetYaw, 8.0F);
            zombie.setDeltaMovement(direction.x * slow, motion.y, direction.z * slow);
            zombie.setYRot(yaw);
            zombie.setYBodyRot(yaw);
            zombie.setYHeadRot(yaw);
         }
      }

      SoundController.burning(zombie, state);
   }

   private static void checkMegaMobAlert(Player player) {
      int zombiesTargetingPlayer = player.level()
         .getEntitiesOfClass(Zombie.class, player.getBoundingBox().inflate(30.0), z -> z.isAlive() && !z.isOnFire() && z.getTarget() == player)
         .size();
      CompoundTag playerData = ZombiePursuitData.of(player);
      if (zombiesTargetingPlayer >= 11) {
         if (!playerData.getBoolean("zombie_pursuit.mega_alert")) {
            playerData.putBoolean("zombie_pursuit.mega_alert", true);
            playStateSound(player, (SoundEvent)ZombiePursuitSounds.MEGA_MOB_INCOMING.get(), 1.0F, 1.0F);
         }
      } else {
         playerData.putBoolean("zombie_pursuit.mega_alert", false);
      }
   }

   public static boolean isChasing(Zombie zombie) {
      ensureChaseData(zombie);
      return (Boolean)ZombiePursuitData.synced(zombie).get(CHASING_DATA);
   }

   private static void setChasing(Zombie zombie, boolean chasing) {
      ensureChaseData(zombie);
      ZombiePursuitData.synced(zombie).set(CHASING_DATA, chasing);
   }

   public static void setChasingPublic(Zombie zombie, boolean chasing) {
      setChasing(zombie, chasing);
   }

   private static void ensureChaseData(Zombie zombie) {
      ZombiePursuitData.Sync data = ZombiePursuitData.synced(zombie);
      if (!data.hasItem(CHASING_DATA)) {
         data.define(CHASING_DATA, false);
      }
   }

   private static void setMovementSpeed(Zombie zombie, double speed) {
      AttributeInstance movementSpeed = zombie.getAttribute(Attributes.MOVEMENT_SPEED);
      if (movementSpeed != null && movementSpeed.getBaseValue() != speed) {
         movementSpeed.setBaseValue(speed);
      }
   }

   public static void setMovementSpeedPublic(Zombie zombie, double speed) {
      setMovementSpeed(zombie, speed);
   }

   private static void stopHorizontalMovement(Zombie zombie) {
      zombie.getNavigation().stop();
      zombie.setDeltaMovement(0.0, zombie.getDeltaMovement().y, 0.0);
   }

   private static void clearSpawnWeapons(Zombie zombie) {
      zombie.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
      zombie.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
      zombie.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
      zombie.setDropChance(EquipmentSlot.OFFHAND, 0.0F);
   }

   private static Vec3 horizontalMovementDirection(Mob mob) {
      Vec3 movement = mob.getDeltaMovement();
      Vec3 horizontal = new Vec3(movement.x, 0.0, movement.z);
      if (horizontal.lengthSqr() >= 1.0E-4) {
         return horizontal.normalize();
      } else {
         float yaw = mob.getYRot() * (float) (Math.PI / 180.0);
         return new Vec3((double)(-Mth.sin(yaw)), 0.0, (double)Mth.cos(yaw));
      }
   }

   private static boolean isGlass(BlockState state) {
      return ZombiePursuitTags.isGlass(state);
   }

   private static void playStateSound(LivingEntity entity, SoundEvent sound, float volume, float pitch) {
      entity.level().playSound(null, entity.blockPosition(), sound, SoundSource.HOSTILE, volume, pitch);
   }
}
