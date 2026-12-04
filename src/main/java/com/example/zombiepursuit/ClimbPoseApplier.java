package com.example.zombiepursuit;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.monster.Zombie;

public final class ClimbPoseApplier {
   private static final int CHANNELS = 8;
   private static final float POSE_TAU = 0.25F;
   private static final float WEIGHT_TAU = 0.4F;
   private static final float HIP_HEIGHT = 12.0F;
   private static final Map<Zombie, ClimbPoseApplier.Smooth> SMOOTH = new WeakHashMap<>();

   private ClimbPoseApplier() {
   }

   public static boolean isBlending(Zombie key) {
      return SMOOTH.containsKey(key);
   }

   public static void apply(HumanoidModel<?> m, Zombie key, int state, float progress, float age) {
      ClimbPoseApplier.Smooth s = SMOOTH.get(key);
      if (s == null) {
         if (state == 0) {
            return;
         }

         s = new ClimbPoseApplier.Smooth();
         s.lastAge = age;
         SMOOTH.put(key, s);
      }

      float dt = Mth.clamp(age - s.lastAge, 0.0F, 4.0F);
      s.lastAge = age;
      if (state != 0) {
         float[] target = new float[8];
         target(state, progress, age, target);
         if (!s.initialized) {
            System.arraycopy(target, 0, s.channels, 0, 8);
            s.initialized = true;
         } else {
            float tau = state == 7 ? 1.6F : (state == 8 ? 0.6F : 0.25F);
            float k = 1.0F - (float)Math.exp((double)(-dt / tau));

            for (int i = 0; i < 8; i++) {
               s.channels[i] = s.channels[i] + (target[i] - s.channels[i]) * k;
            }
         }
      }

      float wantWeight = state != 0 ? 1.0F : 0.0F;
      float tau = wantWeight > s.weight ? 0.4F : 1.6F;
      s.weight = s.weight + (wantWeight - s.weight) * (1.0F - (float)Math.exp((double)(-dt / tau)));
      if (state == 0 && s.weight < 0.02F) {
         SMOOTH.remove(key);
      } else {
         float w = s.weight;
         float[] c = s.channels;
         m.body.xRot = Mth.lerp(w, m.body.xRot, c[0]);
         m.head.xRot = Mth.lerp(w, m.head.xRot, c[1]);
         m.rightArm.xRot = Mth.lerp(w, m.rightArm.xRot, c[2]);
         m.leftArm.xRot = Mth.lerp(w, m.leftArm.xRot, c[3]);
         m.rightArm.zRot = Mth.lerp(w, m.rightArm.zRot, c[4]);
         m.leftArm.zRot = Mth.lerp(w, m.leftArm.zRot, c[5]);
         m.rightLeg.xRot = Mth.lerp(w, m.rightLeg.xRot, c[6]);
         m.leftLeg.xRot = Mth.lerp(w, m.leftLeg.xRot, c[7]);
         m.body.yRot = Mth.lerp(w, m.body.yRot, 0.0F);
         m.body.zRot = Mth.lerp(w, m.body.zRot, 0.0F);
         m.head.yRot = Mth.lerp(w, m.head.yRot, 0.0F);
         m.head.zRot = Mth.lerp(w, m.head.zRot, 0.0F);
         m.rightArm.yRot = Mth.lerp(w, m.rightArm.yRot, 0.0F);
         m.leftArm.yRot = Mth.lerp(w, m.leftArm.yRot, 0.0F);
         m.rightLeg.yRot = Mth.lerp(w, m.rightLeg.yRot, 0.0F);
         m.leftLeg.yRot = Mth.lerp(w, m.leftLeg.yRot, 0.0F);
         m.rightLeg.zRot = Mth.lerp(w, m.rightLeg.zRot, 0.0F);
         m.leftLeg.zRot = Mth.lerp(w, m.leftLeg.zRot, 0.0F);
         float lean = m.body.xRot;
         if (lean > 0.6F) {
            SickPose.torso(m, lean, 0.0F, 0.0F);
         } else {
            float hipZ = 12.0F * Mth.sin(lean);
            float hipY = 12.0F * (Mth.cos(lean) - 1.0F);
            m.rightLeg.z += hipZ;
            m.leftLeg.z += hipZ;
            m.rightLeg.y += hipY;
            m.leftLeg.y += hipY;
         }

         m.hat.copyFrom(m.head);
      }
   }

   private static void target(int state, float progress, float age, float[] o) {
      switch (state) {
         case 1:
            float c = age * 0.78F;
            float right = Mth.sin(c);
            float left = -right;
            o[0] = 0.15F;
            o[1] = -0.2F;
            o[2] = -2.6F + right * 0.3F;
            o[3] = -2.6F + left * 0.3F;
            o[4] = 0.12F;
            o[5] = -0.12F;
            o[6] = -0.9F * Math.max(0.0F, right);
            o[7] = -0.9F * Math.max(0.0F, left);
            break;
         case 2: {
            float a = Mth.clamp(progress / 0.4F, 0.0F, 1.0F);
            float tuck = Mth.sin((float) Math.PI * Mth.clamp(progress * 1.2F, 0.0F, 1.0F));
            o[0] = 0.2F * (1.0F - progress);
            o[1] = -0.3F;
            o[2] = Mth.lerp(a, 0.7F, -2.9F);
            o[3] = Mth.lerp(a, 0.7F, -2.9F);
            o[4] = 0.15F;
            o[5] = -0.15F;
            o[6] = -0.8F * tuck;
            o[7] = -0.45F * tuck;
            break;
         }
         case 3:
            float scramble = 0.2F + 0.5F * Mth.clamp((progress - 0.6F) / 0.4F, 0.0F, 1.0F);
            o[0] = 0.0F;
            o[1] = -0.3F;
            o[2] = -3.0F + 0.12F * Mth.sin(age * 0.7F);
            o[3] = -3.0F + 0.12F * Mth.sin(age * 0.7F + 1.0F);
            o[4] = 0.18F;
            o[5] = -0.18F;
            o[6] = 0.1F + scramble * 0.6F * Mth.sin(age * 1.0F);
            o[7] = 0.1F + scramble * 0.6F * Mth.sin(age * 1.0F + (float) Math.PI);
            break;
         case 4: {
            float push = Mth.clamp(progress / 0.6F, 0.0F, 1.0F);
            float over = Mth.clamp((progress - 0.6F) / 0.4F, 0.0F, 1.0F);
            float knee = Mth.sin((float) Math.PI * Mth.clamp((progress - 0.3F) / 0.5F, 0.0F, 1.0F));
            o[0] = 0.1F + 0.3F * push - 0.25F * over;
            o[1] = -0.25F + 0.25F * over;
            o[2] = Mth.lerp(push, -3.0F, -1.2F) + 1.0F * over;
            o[3] = Mth.lerp(push, -3.0F, -1.2F) + 1.0F * over;
            o[4] = 0.15F;
            o[5] = -0.15F;
            o[6] = -1.1F * knee;
            o[7] = 0.15F * knee;
            break;
         }
         case 5:
            o[0] = 0.3F + 0.25F * progress;
            o[1] = -0.2F;
            o[2] = -0.9F + 0.4F * progress;
            o[3] = -0.9F + 0.4F * progress;
            o[4] = 0.15F;
            o[5] = -0.15F;
            o[6] = -1.1F;
            o[7] = -0.1F;
            break;
         case 6:
            o[0] = 0.25F;
            o[1] = -0.15F;
            o[2] = 0.7F;
            o[3] = 0.7F;
            o[4] = 0.1F;
            o[5] = -0.1F;
            o[6] = -0.3F;
            o[7] = -0.3F;
            break;
         case 7:
            float up = Mth.clamp((progress - 0.25F) / 0.75F, 0.0F, 1.0F);
            up = up * up * (3.0F - 2.0F * up);
            float bend = 1.35F * (1.0F - up);
            o[0] = bend;
            o[1] = 0.3F * (1.0F - up) - 0.1F * up;
            float sway = Mth.sin(age * 0.35F) * 0.08F;
            o[2] = 0.08F + sway;
            o[3] = 0.08F - sway;
            o[4] = 0.1F;
            o[5] = -0.1F;
            o[6] = -0.2F * (1.0F - up) - 0.1F * up * Mth.sin(age * 0.5F);
            o[7] = -0.2F * (1.0F - up) + 0.1F * up * Mth.sin(age * 0.5F);
            break;
         case 8: {
            float push = 0.5F + 0.5F * Mth.sin(age * 0.8F);
            float a = Mth.sin(age * 1.0F);
            float b = Mth.sin(age * 1.0F + 2.3F);
            o[0] = 0.2F + 0.1F * progress + 0.14F * push * progress;
            o[1] = -0.3F;
            o[2] = -1.4F - 0.15F * progress + 0.28F * a;
            o[3] = -1.4F - 0.15F * progress + 0.28F * b;
            o[4] = 0.08F + 0.12F * Mth.sin(age * 0.7F);
            o[5] = -0.08F - 0.12F * Mth.sin(age * 0.7F + 1.4F);
            o[6] = -0.25F;
            o[7] = 0.2F;
         }
      }
   }

   private static final class Smooth {
      final float[] channels = new float[8];
      float weight;
      float lastAge;
      boolean initialized;
   }
}
