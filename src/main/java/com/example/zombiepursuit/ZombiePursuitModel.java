package com.example.zombiepursuit;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.ZombieModel;
import net.minecraft.client.model.HumanoidModel.ArmPose;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TridentItem;

public final class ZombiePursuitModel extends ZombieModel<Zombie> {
   private final HumanoidModel<Zombie> playerAnimation;
   private float partialTick;
   private final float[][] initialPose = new float[7][6];

   public ZombiePursuitModel(ModelPart root) {
      super(root);
      this.playerAnimation = new HumanoidModel(root);
      ModelPart[] parts = this.allParts();

      for (int i = 0; i < parts.length; i++) {
         ModelPart part = parts[i];
         this.initialPose[i] = new float[]{part.x, part.y, part.z, part.xRot, part.yRot, part.zRot};
      }
   }

   private ModelPart[] allParts() {
      return new ModelPart[]{this.head, this.hat, this.body, this.rightArm, this.leftArm, this.rightLeg, this.leftLeg};
   }

   private void resetToInitialPose() {
      ModelPart[] parts = this.allParts();

      for (int i = 0; i < parts.length; i++) {
         float[] pose = this.initialPose[i];
         parts[i].setPos(pose[0], pose[1], pose[2]);
         parts[i].setRotation(pose[3], pose[4], pose[5]);
      }
   }

   public boolean isAggressive(Zombie zombie) {
      return false;
   }

   public void prepareMobModel(Zombie zombie, float limbSwing, float limbSwingAmount, float partialTick) {
      super.prepareMobModel(zombie, limbSwing, limbSwingAmount, partialTick);
      this.partialTick = partialTick;
      this.playerAnimation.prepareMobModel(zombie, limbSwing, limbSwingAmount, partialTick);
      this.playerAnimation.attackTime = this.attackTime;
      this.playerAnimation.riding = this.riding;
      this.playerAnimation.young = this.young;
      this.playerAnimation.crouching = this.crouching;
   }

   public void setupAnim(Zombie zombie, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
      this.resetToInitialPose();
      this.applyRangedArmPoses(zombie);
      boolean swimming = zombie.isVisuallySwimming() || zombie.getPose() == Pose.SWIMMING;
      if (swimming) {
         netHeadYaw = 0.0F;
         headPitch = 0.0F;
      }

      this.playerAnimation.crouching = this.crouching;
      this.playerAnimation.riding = this.riding;
      this.playerAnimation.young = this.young;
      this.playerAnimation.attackTime = this.attackTime;
      this.playerAnimation.rightArmPose = this.rightArmPose;
      this.playerAnimation.leftArmPose = this.leftArmPose;
      this.playerAnimation.head.copyFrom(this.head);
      this.playerAnimation.hat.copyFrom(this.hat);
      this.playerAnimation.body.copyFrom(this.body);
      this.playerAnimation.rightArm.copyFrom(this.rightArm);
      this.playerAnimation.leftArm.copyFrom(this.leftArm);
      this.playerAnimation.rightLeg.copyFrom(this.rightLeg);
      this.playerAnimation.leftLeg.copyFrom(this.leftLeg);
      this.playerAnimation.setupAnim(zombie, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
      this.head.copyFrom(this.playerAnimation.head);
      this.hat.copyFrom(this.playerAnimation.hat);
      this.body.copyFrom(this.playerAnimation.body);
      this.rightArm.copyFrom(this.playerAnimation.rightArm);
      this.leftArm.copyFrom(this.playerAnimation.leftArm);
      this.rightLeg.copyFrom(this.playerAnimation.rightLeg);
      this.leftLeg.copyFrom(this.playerAnimation.leftLeg);
      float duck = ZombieSqueeze.duckAmount(zombie, this.partialTick);
      float crawl = HuskCrawl.amount(zombie, this.partialTick);
      if (duck > 0.001F) {
         FreshStyle.duck(this, zombie, duck, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, this.attackTime);
         if (crawl <= 0.001F) {
            return;
         }
      }

      if (crawl > 0.001F) {
         FreshStyle.crawl(
            this, zombie, crawl, ZombieSqueeze.amount(zombie, this.partialTick), limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, this.attackTime
         );
      } else if (swimming) {
         this.head.xRot = (float) (-Math.PI / 4);
         this.head.yRot = 0.0F;
         this.head.zRot = 0.0F;
         this.hat.copyFrom(this.head);
      } else if (!zombie.isUsingItem() && !hasChargedCrossbow(zombie)) {
         FreshStyle.baseLayer(this, zombie, limbSwing, Mth.clamp(limbSwingAmount, 0.0F, 1.0F), ageInTicks, this.attackTime);
         if (zombie.isOnFire()) {
            BurnPose.apply(this, zombie, limbSwing, limbSwingAmount, ageInTicks);
         } else {
            int climbState = ClimbAnim.state(zombie);
            if (climbState == 0 && !ClimbPoseApplier.isBlending(zombie)) {
               SickPose.apply(this, zombie, limbSwing, limbSwingAmount, ageInTicks);
            } else {
               float climbProgress = ClimbAnim.progress(zombie);
               ClimbPoseApplier.apply(this, zombie, climbState, climbProgress, ageInTicks);
               FreshStyle.climbToCrawl(this, zombie, climbState, climbProgress, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
            }
         }
      }
   }

   private void applyRangedArmPoses(Zombie zombie) {
      this.rightArmPose = ArmPose.EMPTY;
      this.leftArmPose = ArmPose.EMPTY;
      ArmPose main = poseForHand(zombie, InteractionHand.MAIN_HAND);
      ArmPose off = poseForHand(zombie, InteractionHand.OFF_HAND);
      if (zombie.getMainArm() == HumanoidArm.RIGHT) {
         this.rightArmPose = main;
         this.leftArmPose = off;
      } else {
         this.leftArmPose = main;
         this.rightArmPose = off;
      }
   }

   private static ArmPose poseForHand(Zombie zombie, InteractionHand hand) {
      ItemStack stack = zombie.getItemInHand(hand);
      if (stack.isEmpty()) {
         return ArmPose.EMPTY;
      } else {
         if (zombie.getUsedItemHand() == hand && zombie.isUsingItem()) {
            if (stack.getItem() instanceof BowItem) {
               return ArmPose.BOW_AND_ARROW;
            }

            if (stack.getItem() instanceof CrossbowItem) {
               return ArmPose.CROSSBOW_CHARGE;
            }

            if (stack.getItem() instanceof TridentItem) {
               return ArmPose.THROW_SPEAR;
            }
         }

         return stack.getItem() instanceof CrossbowItem && CrossbowItem.isCharged(stack) ? ArmPose.CROSSBOW_HOLD : ArmPose.ITEM;
      }
   }

   private static boolean hasChargedCrossbow(Zombie zombie) {
      ItemStack main = zombie.getMainHandItem();
      ItemStack off = zombie.getOffhandItem();
      return main.getItem() instanceof CrossbowItem && CrossbowItem.isCharged(main) || off.getItem() instanceof CrossbowItem && CrossbowItem.isCharged(off);
   }

   private void applyClimbingPose(float ageInTicks) {
      float cycle = ageInTicks * 0.38F;
      float rightPull = Mth.sin(cycle);
      float leftPull = Mth.sin(cycle + (float) Math.PI);
      this.body.xRot = 0.28F;
      this.head.xRot = -0.25F;
      this.head.yRot = 0.0F;
      this.head.zRot = 0.0F;
      this.hat.xRot = this.head.xRot;
      this.hat.yRot = 0.0F;
      this.hat.zRot = 0.0F;
      this.rightArm.xRot = -1.15F - rightPull * 0.65F;
      this.leftArm.xRot = -1.15F - leftPull * 0.65F;
      this.rightArm.yRot = -0.18F;
      this.leftArm.yRot = 0.18F;
      this.rightArm.zRot = 0.12F + rightPull * 0.08F;
      this.leftArm.zRot = -0.12F - leftPull * 0.08F;
      this.rightLeg.xRot = -0.28F - rightPull * 0.18F;
      this.leftLeg.xRot = -0.28F - leftPull * 0.18F;
      this.rightLeg.yRot = 0.0F;
      this.leftLeg.yRot = 0.0F;
      this.rightLeg.zRot = 0.0F;
      this.leftLeg.zRot = 0.0F;
   }
}
