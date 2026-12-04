package com.example.zombiepursuit;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "zombies_are_runners",
   bus = EventBusSubscriber.Bus.GAME
)
public final class ZombieRangedCombat {
   private static final String TRIDENT_THROWN_KEY = "zombie_pursuit.trident_thrown";
   private static final String BOW_CHARGE_KEY = "zombie_pursuit.bow_charge";
   private static final String CROSSBOW_LOAD_KEY = "zombie_pursuit.crossbow_load";
   private static final String RANGED_COOLDOWN_KEY = "zombie_pursuit.ranged_cd";
   private static final int BOW_CHARGE_TICKS = 28;
   private static final int CROSSBOW_LOAD_TICKS = 35;
   private static final int CROSSBOW_AFTER_SHOT_COOLDOWN = 25;
   private static final int BOW_AFTER_SHOT_COOLDOWN = 15;
   private static final double MAX_RANGE = 48.0;
   private static final double MIN_RANGE = 3.5;

   private ZombieRangedCombat() {
   }

   @SubscribeEvent
   public static void onZombieTick(EntityTickEvent.Post event) {
      if (event.getEntity() instanceof Zombie zombie) {
         if (!zombie.level().isClientSide() && zombie.isAlive()) {
            if ((Boolean)ZombiePursuitConfig.ENABLE_MOD.get()) {
               if ((Boolean)ZombiePursuitConfig.ENABLE_VANILLA_RANGED_WEAPONS.get()) {
                  LivingEntity target = zombie.getTarget();
                  if (target != null && target.isAlive()) {
                     ItemStack main = zombie.getMainHandItem();
                     if (main.isEmpty()) {
                        resetCharge(zombie);
                     } else {
                        CompoundTag data = ZombiePursuitData.of(zombie);
                        int cd = data.getInt("zombie_pursuit.ranged_cd");
                        if (cd > 0) {
                           data.putInt("zombie_pursuit.ranged_cd", cd - 1);
                           if (zombie.isUsingItem()) {
                              zombie.stopUsingItem();
                           }
                        } else {
                           double dist = (double)zombie.distanceTo(target);
                           if (!(dist > 48.0)) {
                              if (dist < 3.5) {
                                 resetCharge(zombie);
                              } else if (zombie.hasLineOfSight(target)) {
                                 lookAt(zombie, target);
                                 if (main.getItem() instanceof BowItem) {
                                    tickBow(zombie, target, main);
                                 } else if (main.getItem() instanceof CrossbowItem) {
                                    tickCrossbow(zombie, target, main);
                                 } else if (main.getItem() instanceof TridentItem) {
                                    tickTrident(zombie, target, main);
                                 }
                              }
                           }
                        }
                     }
                  } else {
                     resetCharge(zombie);
                  }
               }
            }
         }
      }
   }

   private static void tickBow(Zombie zombie, LivingEntity target, ItemStack bow) {
      CompoundTag data = ZombiePursuitData.of(zombie);
      int charge = data.getInt("zombie_pursuit.bow_charge") + 1;
      data.putInt("zombie_pursuit.bow_charge", charge);
      if (!zombie.isUsingItem()) {
         zombie.startUsingItem(InteractionHand.MAIN_HAND);
      }

      if (charge >= 28) {
         data.putInt("zombie_pursuit.bow_charge", 0);
         zombie.releaseUsingItem();
         shootArrow(zombie, target, bow, 1.6F);
         data.putInt("zombie_pursuit.ranged_cd", 15);
      }
   }

   private static void tickCrossbow(Zombie zombie, LivingEntity target, ItemStack crossbow) {
      CompoundTag data = ZombiePursuitData.of(zombie);
      if (!CrossbowItem.isCharged(crossbow) && data.getInt("zombie_pursuit.crossbow_load") < 35) {
         int load = data.getInt("zombie_pursuit.crossbow_load") + 1;
         data.putInt("zombie_pursuit.crossbow_load", load);
         if (!zombie.isUsingItem()) {
            zombie.startUsingItem(InteractionHand.MAIN_HAND);
         }

         if (load >= 35) {
            crossbow.set(net.minecraft.core.component.DataComponents.CHARGED_PROJECTILES,
                    net.minecraft.world.item.component.ChargedProjectiles.of(java.util.List.of(new ItemStack(net.minecraft.world.item.Items.ARROW))));
            zombie.level().playSound(null, zombie.getX(), zombie.getY(), zombie.getZ(), SoundEvents.CROSSBOW_LOADING_END, SoundSource.HOSTILE, 1.0F, 1.0F);
         }
      } else {
         crossbow.remove(net.minecraft.core.component.DataComponents.CHARGED_PROJECTILES);
         data.putInt("zombie_pursuit.crossbow_load", 0);
         if (zombie.isUsingItem()) {
            zombie.stopUsingItem();
         }

         shootArrow(zombie, target, crossbow, 1.8F);
         zombie.level().playSound(null, zombie.getX(), zombie.getY(), zombie.getZ(), SoundEvents.CROSSBOW_SHOOT, SoundSource.HOSTILE, 1.0F, 1.0F);
         data.putInt("zombie_pursuit.ranged_cd", 25);
      }
   }

   private static void tickTrident(Zombie zombie, LivingEntity target, ItemStack trident) {
      CompoundTag data = ZombiePursuitData.of(zombie);
      if (!data.getBoolean("zombie_pursuit.trident_thrown")) {
         if (!zombie.isUsingItem()) {
            zombie.startUsingItem(InteractionHand.MAIN_HAND);
         }

         int charge = data.getInt("zombie_pursuit.bow_charge") + 1;
         data.putInt("zombie_pursuit.bow_charge", charge);
         if (charge >= 15) {
            data.putInt("zombie_pursuit.bow_charge", 0);
            zombie.stopUsingItem();
            ThrownTrident thrown = new ThrownTrident(zombie.level(), zombie, trident.copy());
            Vec3 aim = aimVector(zombie, target);
            thrown.shoot(aim.x, aim.y, aim.z, 2.5F, 1.0F);
            zombie.level().addFreshEntity(thrown);
            zombie.level().playSound(null, zombie.getX(), zombie.getY(), zombie.getZ(), SoundEvents.TRIDENT_THROW, SoundSource.HOSTILE, 1.0F, 1.0F);
            data.putBoolean("zombie_pursuit.trident_thrown", true);
            zombie.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
         }
      }
   }

   private static void shootArrow(Zombie zombie, LivingEntity target, ItemStack weapon, float velocity) {
      Arrow arrow = new Arrow(EntityType.ARROW, zombie.level());
      arrow.setOwner(zombie);
      arrow.setBaseDamage(3.0);
      Vec3 aim = aimVector(zombie, target);
      arrow.shoot(aim.x, aim.y, aim.z, velocity, 1.5F);
      net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> flame =
            zombie.level().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getOrThrow(Enchantments.FLAME);
      if (weapon.getEnchantmentLevel(flame) > 0) {
         arrow.igniteForSeconds(100);
      }

      zombie.level().addFreshEntity(arrow);
      zombie.level()
         .playSound(
            null,
            zombie.getX(),
            zombie.getY(),
            zombie.getZ(),
            SoundEvents.SKELETON_SHOOT,
            SoundSource.HOSTILE,
            1.0F,
            1.0F / (zombie.getRandom().nextFloat() * 0.4F + 0.8F)
         );
   }

   private static Vec3 aimVector(Zombie zombie, LivingEntity target) {
      double dx = target.getX() - zombie.getX();
      double dy = target.getY(0.35) - zombie.getEyeY();
      double dz = target.getZ() - zombie.getZ();
      double horiz = Math.sqrt(dx * dx + dz * dz);
      dy += horiz * 0.08;
      double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
      return len < 1.0E-4 ? new Vec3(0.0, 0.0, 1.0) : new Vec3(dx / len, dy / len, dz / len);
   }

   private static void lookAt(Zombie zombie, LivingEntity target) {
      Vec3 aim = aimVector(zombie, target);
      float yaw = (float)(Mth.atan2(-aim.x, aim.z) * (180.0 / Math.PI));
      float pitch = (float)(Mth.atan2(-aim.y, Math.sqrt(aim.x * aim.x + aim.z * aim.z)) * (180.0 / Math.PI));
      zombie.setYRot(yaw);
      zombie.setYBodyRot(yaw);
      zombie.setYHeadRot(yaw);
      zombie.setXRot(pitch);
   }

   private static void resetCharge(Zombie zombie) {
      CompoundTag data = ZombiePursuitData.of(zombie);
      data.putInt("zombie_pursuit.bow_charge", 0);
      data.putInt("zombie_pursuit.crossbow_load", 0);
      if (zombie.isUsingItem()) {
         zombie.stopUsingItem();
      }
   }
}
