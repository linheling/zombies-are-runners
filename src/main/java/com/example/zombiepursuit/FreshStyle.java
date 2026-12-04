package com.example.zombiepursuit;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.monster.Zombie;

public final class FreshStyle {
   private static final float SHOULDER_Y = 12.0F;
   private static final float SHOULDER_Z = -3.0F;
   private static final float BODY_PITCH = 1.35F;
   private static final float ARM_Y = 14.0F;
   private static final float HIP_Z = 8.0F;
   private static final float HEAD_Y = 15.0F;
   private static final float HEAD_Z = -6.0F;

   private FreshStyle() {
   }

   public static float skew(float x, float k) {
      return Mth.cos(x + Mth.cos(x) / k);
   }

   public static float ease(float t) {
      t = Mth.clamp(t, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   public static float phase(Zombie z) {
      return (float)((long)z.getId() * 2654435761L & 65535L) / 65535.0F * (float) (Math.PI * 2);
   }

   public static void baseLayer(HumanoidModel<?> m, Zombie z, float limbSwing, float amt, float age, float attackTime) {
      float ph = phase(z);
      float breath = Mth.sin(age / 80.0F * (float) (Math.PI * 2) + ph);
      float rest = 1.0F - Math.min(1.0F, amt * 2.0F);
      m.body.xRot += breath / 55.0F * (0.6F + 0.4F * rest);
      m.head.xRot -= breath / 90.0F * (0.6F + 0.4F * rest);
      m.rightArm.zRot += breath / 60.0F * rest;
      m.leftArm.zRot -= breath / 60.0F * rest;
      if (attackTime > 0.0F) {
         float lunge = Mth.sin((float) Math.PI * attackTime);
         m.body.xRot += 0.26F * lunge;
         m.body.yRot = m.body.yRot + 0.1F * Mth.sin((float) (Math.PI * 2) * attackTime) * ((z.getId() & 1) == 0 ? 1.0F : -1.0F);
         m.head.xRot -= 0.18F * lunge;
      }

      float ht = (float)z.hurtTime;
      if (ht > 0.0F) {
         float hurt = -Mth.sin(ht * 0.5F) * ht / 10.0F;
         float side = (z.getId() & 1) == 0 ? 1.0F : -1.0F;
         m.head.xRot += 0.55F * hurt;
         m.head.zRot += 0.15F * hurt * side;
         m.body.xRot -= 0.14F * hurt;
         m.body.zRot += 0.08F * hurt * side;
         m.body.yRot = m.body.yRot + 0.22F * Mth.cos(limbSwing / 3.0F) * hurt;
         m.rightArm.xRot -= 0.45F * hurt;
         m.leftArm.xRot -= 0.45F * hurt;
         m.rightArm.zRot += 0.3F * hurt;
         m.leftArm.zRot -= 0.3F * hurt;
         m.rightLeg.xRot -= 0.35F * hurt;
         m.leftLeg.xRot += 0.35F * hurt;
      }
   }

   public static void climbToCrawl(
      HumanoidModel<?> m, Zombie z, int state, float progress, float limbSwing, float limbSwingAmount, float age, float netHeadYaw, float headPitch
   ) {
      float w = switch (state) {
         case 4 -> ease((progress - 0.5F) / 0.5F);
         case 5 -> ease((progress - 0.4F) / 0.6F);
         default -> 0.0F;
         case 7 -> 1.0F - ease((progress - 0.1F) / 0.6F);
      };
      if (w > 0.001F) {
         crawl(m, z, w, limbSwing, limbSwingAmount, age, netHeadYaw, headPitch, 0.0F);
      }
   }

   public static void duck(
      HumanoidModel<?> m, Zombie z, float w, float limbSwing, float limbSwingAmount, float age, float netHeadYaw, float headPitch, float attackTime
   ) {
      float ph = phase(z);
      float amt = Mth.clamp(limbSwingAmount, 0.0F, 1.0F);
      float move = Mth.clamp(amt * 1.6F, 0.0F, 1.0F);
      float ls = limbSwing * 0.6662F * 0.8F;
      float sA = skew(ls, 2.6F);
      float sB = skew(ls + (float) Math.PI, 2.6F);
      float c = Mth.cos(ls);
      float s = Mth.sin(ls);
      float c2 = Mth.cos(2.0F * ls);
      float s2 = Mth.sin(2.0F * ls);
      float breath = Mth.sin(age / 70.0F * (float) (Math.PI * 2) + ph);
      float lunge = attackTime > 0.0F ? Mth.sin((float) Math.PI * attackTime) : 0.0F;
      float ht = (float)z.hurtTime;
      float hurt = ht > 0.0F ? -Mth.sin(ht * 0.5F) * ht / 10.0F : 0.0F;
      float bob = 0.35F * c2 * move + 0.12F * breath;
      float bodyYaw = 0.1F * c * move;
      float bodyPitch = 0.55F + 0.04F * s2 * move + 0.02F * breath + 0.2F * lunge - 0.1F * hurt;
      blend(m.body, w, 0.0F, 3.2F + bob, 0.0F, bodyPitch, bodyYaw, 0.04F * s * move);
      blend(
         m.head,
         w,
         0.0F,
         4.2F + bob,
         0.0F,
         headPitch * (float) (Math.PI / 180.0) - 0.22F - 0.35F * hurt - 0.15F * lunge,
         netHeadYaw * (float) (Math.PI / 180.0) - bodyYaw * 0.8F,
         -0.03F * s * move
      );
      blend(m.rightArm, w, -5.0F, 5.2F + bob, 0.0F, 0.45F + sA * 0.5F * move - 1.0F * lunge, -0.04F * c * move, 0.08F);
      blend(m.leftArm, w, 5.0F, 5.2F + bob, 0.0F, 0.45F + sB * 0.5F * move - 1.0F * lunge, 0.04F * c * move, -0.08F);
      blend(m.rightLeg, w, -1.9F, 12.2F - Math.max(0.0F, -sB) * 1.6F * move, 4.0F, sB * 0.55F * move - 0.12F, 0.0F, 0.04F);
      blend(m.leftLeg, w, 1.9F, 12.2F - Math.max(0.0F, -sA) * 1.6F * move, 4.0F, sA * 0.55F * move - 0.12F, 0.0F, -0.04F);
      m.hat.copyFrom(m.head);
   }

   private static void blend(ModelPart part, float w, float x, float y, float z, float rx, float ry, float rz) {
      part.x = Mth.lerp(w, part.x, x);
      part.y = Mth.lerp(w, part.y, y);
      part.z = Mth.lerp(w, part.z, z);
      part.xRot = Mth.lerp(w, part.xRot, rx);
      part.yRot = Mth.lerp(w, part.yRot, ry);
      part.zRot = Mth.lerp(w, part.zRot, rz);
   }

   public static void crawl(
      HumanoidModel<?> m, Zombie z, float w, float limbSwing, float limbSwingAmount, float age, float netHeadYaw, float headPitch, float attackTime
   ) {
      crawl(m, z, w, 0.0F, limbSwing, limbSwingAmount, age, netHeadYaw, headPitch, attackTime);
   }

   public static void crawl(
      HumanoidModel<?> m,
      Zombie z,
      float w,
      float prone,
      float limbSwing,
      float limbSwingAmount,
      float age,
      float netHeadYaw,
      float headPitch,
      float attackTime
   ) {
      float ph = phase(z);
      float amt = Mth.clamp(limbSwingAmount, 0.0F, 1.0F);
      float move = Mth.clamp(amt * 1.6F, 0.0F, 1.0F);
      float ls = limbSwing * 0.6662F * (0.9F - 0.2F * prone);
      float pr = Mth.clamp(prone, 0.0F, 1.0F);
      float calmBob = 1.0F - 0.7F * pr;
      float sA = skew(ls, 2.4F);
      float sB = skew(ls + (float) Math.PI, 2.4F);
      float c = Mth.cos(ls);
      float s = Mth.sin(ls);
      float s2 = Mth.sin(2.0F * ls);
      float c2 = Mth.cos(2.0F * ls);
      float breath = Mth.sin(age / 60.0F * (float) (Math.PI * 2) + ph);
      float armAmp = 0.95F * move;
      float legAmp = 0.85F * move;
      float armRX = sA * armAmp;
      float armLX = sB * armAmp;
      float legRX = sB * legAmp;
      float legLX = sA * legAmp;
      float liftArmR = Math.max(0.0F, -sA) * 2.4F * move * (1.0F - pr);
      float liftArmL = Math.max(0.0F, -sB) * 2.4F * move * (1.0F - pr);
      float liftLegR = Math.max(0.0F, -sB) * 2.0F * move * (1.0F - pr);
      float liftLegL = Math.max(0.0F, -sA) * 2.0F * move * (1.0F - pr);
      float bodyYaw = (0.2F + 0.12F * pr) * c * move;
      float bodyRoll = 0.09F * s * move * (1.0F - 0.5F * pr);
      float bodyPitch = Mth.lerp(pr, 1.35F, 1.52F) + 0.05F * s2 * move * calmBob + 0.025F * breath;
      float bob = (0.55F * c2 * move + 0.18F * breath) * calmBob;
      float lunge = attackTime > 0.0F ? Mth.sin((float) Math.PI * attackTime) : 0.0F;
      bodyPitch += 0.22F * lunge;
      armRX -= 1.1F * lunge;
      armLX -= 1.1F * lunge;
      float ht = (float)z.hurtTime;
      float hurt = ht > 0.0F ? -Mth.sin(ht * 0.5F) * ht / 10.0F : 0.0F;
      bodyPitch -= 0.12F * hurt;
      float shoulderY = Mth.lerp(pr, 12.0F, 21.0F) + bob;
      float shoulderZ = Mth.lerp(pr, -3.0F, -4.0F);
      float armY = Mth.lerp(pr, 14.0F, 21.0F) + bob;
      float hipY = Mth.lerp(pr, 12.0F, 21.0F);
      float hipZ = Mth.lerp(pr, 8.0F, 9.0F);
      blend(m.body, w, 0.0F, shoulderY, shoulderZ, bodyPitch, bodyYaw, bodyRoll);
      float proneArmR = -1.35F - 0.55F * sA * move + 0.3F * lunge;
      float proneArmL = -1.35F - 0.55F * sB * move + 0.3F * lunge;
      float rArmX = Mth.lerp(pr, armRX, proneArmR);
      float lArmX = Mth.lerp(pr, armLX, proneArmL);
      float rArmZ = Mth.lerp(pr, 0.05F + 0.07F * Math.max(0.0F, sA) * move, 0.3F + 0.25F * Math.max(0.0F, -sA) * move);
      float lArmZ = Mth.lerp(pr, -0.05F - 0.07F * Math.max(0.0F, sB) * move, -0.3F - 0.25F * Math.max(0.0F, -sB) * move);
      blend(m.rightArm, w, -5.0F - 0.35F * sA * move, armY - liftArmR, shoulderZ - 0.5F * sA * move, rArmX, -0.05F * c * move, rArmZ);
      blend(m.leftArm, w, 5.0F + 0.35F * sB * move, armY - liftArmL, shoulderZ - 0.5F * sB * move, lArmX, 0.05F * c * move, lArmZ);
      float rLegX = Mth.lerp(pr, legRX, 1.5F + 0.2F * sB * move);
      float lLegX = Mth.lerp(pr, legLX, 1.5F + 0.2F * sA * move);
      float rLegZ = Mth.lerp(pr, 0.05F + 0.05F * Math.max(0.0F, -sB) * move, 0.1F + 0.08F * Math.max(0.0F, sB) * move);
      float lLegZ = Mth.lerp(pr, -0.05F - 0.05F * Math.max(0.0F, -sA) * move, -0.1F - 0.08F * Math.max(0.0F, sA) * move);
      blend(m.rightLeg, w, -1.9F - 0.3F * sB * move, hipY - liftLegR, hipZ + 0.6F * sB * move * (1.0F - pr), rLegX, 0.0F, rLegZ);
      blend(m.leftLeg, w, 1.9F + 0.3F * sA * move, hipY - liftLegL, hipZ + 0.6F * sA * move * (1.0F - pr), lLegX, 0.0F, lLegZ);
      float headX = headPitch * (float) (Math.PI / 180.0) + 0.07F * s2 * move * calmBob - 0.04F * breath - 0.18F * lunge - 0.5F * hurt - 0.35F * pr;
      float headY = netHeadYaw * (float) (Math.PI / 180.0) - bodyYaw * 0.85F;
      float headZ = -bodyRoll * 0.8F + 0.04F * s * move;
      blend(m.head, w, -0.4F * s * move, Mth.lerp(pr, 15.0F, 20.0F) + bob, Mth.lerp(pr, -6.0F, -6.5F) + 0.4F * c * move, headX, headY, headZ);
      m.hat.copyFrom(m.head);
   }
}
