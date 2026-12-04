package com.example.zombiepursuit;

import java.util.Arrays;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.monster.Zombie;

public final class BurnPose {
   private static final int PANIC = 3;
   private static final int[] TRIES = new int[]{0, 1, 2, 4, 5, 6, 7};
   private static final float SLOT = 8.0F;
   private static final float XFADE = 3.0F;
   private static final float FADE_IN = 2.0F;
   private static final Map<Zombie, float[]> STATE = new WeakHashMap<>();
   private static final float[] CUR = new float[12];
   private static final float[] PREV = new float[12];

   private BurnPose() {
   }

   private static float hash(float n) {
      double v = Math.sin((double)n * 12.9898) * 43758.5453;
      return (float)(v - Math.floor(v));
   }

   private static float twitch(float t, float seed) {
      float i = (float)Math.floor((double)t);
      float f = t - i;
      float a = hash(i + seed) * 2.0F - 1.0F;
      float b = hash(i + 1.0F + seed) * 2.0F - 1.0F;
      float u = Mth.clamp(f * 5.0F, 0.0F, 1.0F);
      u = u * u * (3.0F - 2.0F * u);
      return Mth.lerp(u, a, b);
   }

   private static float hit(float t, float seed) {
      float v = 0.62F * Mth.sin(t) + 0.38F * Mth.sin(t * 1.618F + seed * 3.0F);
      float k = (float)Math.pow((double)Math.max(0.0F, v), 1.5) * 1.5F;
      return Math.min(1.0F, k);
   }

   private static float wob(float t, float seed) {
      return 0.62F * Mth.sin(t + seed) + 0.28F * Mth.sin(t * 1.55F + seed * 2.1F) + 0.1F * Mth.sin(t * 2.2F + seed * 0.7F);
   }

   private static void rArm(float[] o, float x, float in, float zIn) {
      o[6] = x;
      o[7] = -in;
      o[8] = -zIn;
   }

   private static void lArm(float[] o, float x, float in, float zIn) {
      o[9] = x;
      o[10] = in;
      o[11] = zIn;
   }

   private static void mainArm(float[] o, boolean right, float x, float in, float zIn) {
      if (right) {
         rArm(o, x, in, zIn);
      } else {
         lArm(o, x, in, zIn);
      }
   }

   private static void offArm(float[] o, boolean right, float x, float in, float zIn) {
      if (right) {
         lArm(o, x, in, zIn);
      } else {
         rArm(o, x, in, zIn);
      }
   }

   private static int choose(int slot, float ph, float off, int fav) {
      float r = hash((float)slot * 3.7F + ph * 5.0F);
      if (r < 0.3F) {
         return 3;
      } else {
         return r < 0.5F ? fav : TRIES[Math.min(TRIES.length - 1, (int)(hash((float)slot * 5.9F + ph * 2.0F) * (float)TRIES.length))];
      }
   }

   private static void pose(int act, float t, float ph, boolean right, float side, float[] o) {
      Arrays.fill(o, 0.0F);
      switch (act) {
         case 0: {
            float k = hit(t * 1.05F, ph);
            o[0] = 0.18F + 0.04F * k;
            o[2] = 0.02F * side * k;
            o[3] = 0.1F + 0.1F * k;
            o[4] = 0.06F * side * k;
            o[5] = 0.07F * side * k;
            mainArm(o, right, -1.95F - 0.32F * k + 0.1F * wob(t * 0.4F, ph), 0.24F + 0.28F * k, 0.05F);
            offArm(o, right, -1.0F + 0.45F * wob(t * 0.5F, ph + 1.0F), 0.0F, -(0.5F + 0.2F * wob(t * 0.4F, ph + 2.0F)));
            break;
         }
         case 1: {
            float kr = hit(t, ph);
            float kl = hit(t + 2.6F, ph + 1.0F);
            o[0] = 0.34F + 0.02F * (kr + kl);
            o[1] = 0.05F * (kr - kl);
            o[3] = 0.4F;
            o[4] = -o[1] * 1.5F;
            rArm(o, -1.0F + 0.2F * kr - 0.1F * wob(t * 0.3F, ph), 0.8F + 0.15F * kr, 0.05F);
            lArm(o, -1.0F + 0.2F * kl - 0.1F * wob(t * 0.3F, ph + 3.0F), 0.8F + 0.15F * kl, 0.05F);
            break;
         }
         case 2: {
            float kr = hit(t * 1.1F, ph);
            float kl = hit(t * 1.1F + 2.3F, ph + 1.0F);
            o[0] = 0.78F + 0.03F * (kr + kl);
            o[2] = 0.025F * (kr - kl);
            o[3] = 0.3F;
            o[4] = 0.1F * (kr - kl);
            rArm(o, 0.25F + 0.5F * kr, 0.08F, 0.12F);
            lArm(o, 0.25F + 0.5F * kl, 0.08F, 0.12F);
            break;
         }
         case 3:
            o[0] = -0.12F + 0.1F * wob(t * 0.8F, ph);
            o[1] = 0.16F * wob(t * 0.7F, ph + 1.0F);
            o[2] = 0.1F * wob(t * 0.9F, ph + 2.0F);
            o[3] = -0.52F + 0.2F * wob(t * 0.9F, ph + 3.0F);
            o[4] = 0.2F * wob(t * 1.1F, ph + 4.0F);
            o[5] = 0.1F * wob(t * 0.8F, ph + 5.0F);
            rArm(o, -2.4F + 0.5F * wob(t * 1.0F, ph + 6.0F), 0.1F * wob(t, ph + 7.0F), -(0.35F + 0.3F * wob(t * 0.8F, ph + 8.0F)));
            lArm(o, -2.4F + 0.5F * wob(t * 1.0F, ph + 9.0F), 0.1F * wob(t, ph + 10.0F), -(0.35F + 0.3F * wob(t * 0.8F, ph + 11.0F)));
            break;
         case 4: {
            float k = hit(t * 1.1F, ph);
            o[0] = 0.24F;
            o[1] = -0.22F * side;
            o[3] = 0.38F;
            o[4] = 0.45F * side;
            float slide = 0.5F + 0.5F * Mth.sin(t * 0.35F + ph);
            mainArm(o, right, -1.3F - 0.1F * k, 0.55F + 0.25F * slide + 0.2F * k, 0.05F);
            offArm(o, right, -1.25F + 0.06F * wob(t, ph), 0.38F, 0.05F);
            break;
         }
         case 5:
            float sweep = 0.5F + 0.5F * Mth.sin(t * 0.85F + ph);
            o[0] = 0.22F;
            o[1] = -0.1F * side;
            o[3] = 0.2F;
            o[4] = -0.45F * side;
            mainArm(o, right, -1.55F + 0.35F * sweep, 0.45F + 0.5F * sweep, 0.05F);
            offArm(o, right, -0.55F + 0.15F * wob(t * 0.5F, ph), 0.0F, -0.22F);
            break;
         case 6: {
            float k = hit(t * 1.0F, ph);
            o[0] = 0.26F;
            o[1] = 0.25F * side;
            o[3] = 0.1F;
            o[4] = 0.55F * side;
            mainArm(o, right, 0.8F + 0.3F * k, -0.05F, -0.18F);
            offArm(o, right, -0.55F + 0.15F * wob(t * 0.5F, ph + 1.0F), 0.0F, -0.7F);
            break;
         }
         default:
            float tw = Mth.sin(t * 0.9F + ph);
            o[0] = 0.22F;
            o[1] = 0.26F * tw;
            o[2] = 0.08F * Mth.sin(t * 1.1F + ph);
            o[3] = 0.2F;
            o[4] = -0.15F * tw;
            rArm(o, -0.45F + 0.45F * Mth.sin(t * 1.8F + ph), 0.0F, -(0.5F + 0.15F * Mth.sin(t * 1.4F + ph + 1.0F)));
            lArm(o, -0.45F + 0.45F * Mth.sin(t * 1.8F + ph + 2.1F), 0.0F, -(0.5F + 0.15F * Mth.sin(t * 1.4F + ph + 3.0F)));
      }
   }

   public static void apply(HumanoidModel<?> m, Zombie z, float limbSwing, float limbSwingAmount, float age) {
      int h = z.getUUID().hashCode();
      float ph = (float)(h >>> 5 & 1023) / 1023.0F * (float) (Math.PI * 2);
      boolean right = (h >>> 3 & 1) == 1;
      float side = right ? 1.0F : -1.0F;
      int fav = TRIES[Math.floorMod(h >>> 9, TRIES.length)];
      float[] st = STATE.get(z);
      if (st == null || age - st[1] > 3.0F || age < st[1]) {
         st = new float[16];
         st[0] = age;
         st[1] = age;
         st[3] = Float.NaN;
         STATE.put(z, st);
      }

      float dt = Math.max(0.0F, age - st[1]);
      st[1] = age;
      float tIgn = age - st[0];
      float t = (age + ph * 10.0F) * 0.95F;
      float off = ph * 3.0F;
      float local = tIgn + off;
      int slot = (int)Math.floor((double)(local / 8.0F));
      float inSlot = local - (float)slot * 8.0F;
      int act = tIgn < 30.0F ? 3 : choose(slot, ph, off, fav);
      int prevAct = tIgn - 8.0F < 30.0F ? 3 : choose(slot - 1, ph, off, fav);
      pose(act, t, ph, right, side, CUR);
      float x = Mth.clamp(inSlot / 3.0F, 0.0F, 1.0F);
      x = x * x * (3.0F - 2.0F * x);
      if (x < 1.0F && prevAct != act) {
         pose(prevAct, t, ph, right, side, PREV);

         for (int i = 0; i < 12; i++) {
            CUR[i] = Mth.lerp(x, PREV[i], CUR[i]);
         }
      }

      float desp = Mth.clamp(tIgn / 160.0F, 0.0F, 1.0F);
      float amp = 0.75F + 0.5F * desp;
      float fit = (float)Math.pow((double)Math.max(0.0F, Mth.sin(age * 0.21F + ph * 2.0F + 1.3F * Mth.sin(age * 0.05F))), 2.0);
      float u1 = twitch(age * 0.27F, ph + 1.1F);
      float u2 = twitch(age * 0.23F, ph + 2.9F);
      float u3 = twitch(age * 0.31F, ph + 4.7F);
      float u4 = twitch(age * 0.29F, ph + 6.3F);
      float u5 = twitch(age * 0.25F, ph + 8.1F);
      float u6 = twitch(age * 0.33F, ph + 9.7F);
      float u7 = twitch(age * 0.28F, ph + 11.3F);
      float u8 = twitch(age * 0.24F, ph + 13.1F);
      float u9 = twitch(age * 0.35F, ph + 15.7F);
      CUR[0] = CUR[0] + amp * (0.28F * u2 + 0.3F * fit * Mth.sin(age * 1.35F + ph));
      CUR[1] = CUR[1] + amp * (0.5F * u1 + 0.35F * fit * Mth.sin(age * 1.7F + ph + 1.0F));
      CUR[2] = CUR[2] + amp * (0.22F * u3 + 0.12F * fit * Mth.sin(age * 1.1F + ph));
      CUR[3] = CUR[3] + amp * (-0.4F * fit + 0.32F * u3);
      CUR[4] = CUR[4] + amp * (0.85F * u1 + 0.3F * fit * Mth.sin(age * 2.1F + ph));
      CUR[5] = CUR[5] + amp * 0.4F * u2;
      CUR[6] = CUR[6] + amp * (0.85F * u4 + 0.55F * fit * Mth.sin(age * 1.9F + ph));
      CUR[7] = CUR[7] + amp * 0.45F * u5;
      CUR[8] = CUR[8] + amp * (0.4F * u6 + 0.3F * fit);
      CUR[9] = CUR[9] + amp * (0.85F * u7 + 0.55F * fit * Mth.sin(age * 1.8F + ph + 2.0F));
      CUR[10] = CUR[10] + amp * 0.45F * u8;
      CUR[11] = CUR[11] + amp * (0.4F * u9 - 0.3F * fit);
      float shake = 0.5F * Mth.sin(age * 2.3F + ph) + 0.5F * Mth.sin(age * 3.1F + ph * 2.0F);
      CUR[2] = CUR[2] + 0.04F * shake;
      CUR[5] = CUR[5] + 0.05F * shake;
      if (Float.isNaN(st[3])) {
         System.arraycopy(CUR, 0, st, 3, 12);
      } else {
         float alpha = 1.0F - (float)Math.exp((double)(-dt * 0.8F));

         for (int i = 0; i < 12; i++) {
            st[3 + i] = Mth.lerp(alpha, st[3 + i], CUR[i]);
            CUR[i] = st[3 + i];
         }
      }

      float f = Mth.clamp(tIgn / 2.0F, 0.0F, 1.0F);
      f = f * f * (3.0F - 2.0F * f);
      float bx = Mth.clamp(Mth.lerp(f, m.body.xRot, CUR[0]), -0.6F, 1.05F);
      float by = Mth.lerp(f, m.body.yRot, CUR[1]);
      float bz = Mth.lerp(f, m.body.zRot, CUR[2]);
      float hx = Mth.lerp(f, m.head.xRot, CUR[3]);
      float hy = Mth.clamp(Mth.lerp(f, m.head.yRot, CUR[4]), -1.3F, 1.3F);
      float hz = Mth.lerp(f, m.head.zRot, CUR[5]);
      SickPose.torso(m, bx, by, bz);
      m.head.setRotation(hx + bx * 0.5F, hy, hz);
      m.hat.copyFrom(m.head);
      m.rightArm
         .setRotation(
            Mth.lerp(f, m.rightArm.xRot, CUR[6]), Mth.lerp(f, m.rightArm.yRot, CUR[7]), Mth.lerp(f, m.rightArm.zRot, CUR[8])
         );
      m.leftArm
         .setRotation(
            Mth.lerp(f, m.leftArm.xRot, CUR[9]), Mth.lerp(f, m.leftArm.yRot, CUR[10]), Mth.lerp(f, m.leftArm.zRot, CUR[11])
         );
      float lk = f * amp;
      float lr = twitch(age * 0.28F, ph + 20.0F);
      float ll = twitch(age * 0.31F, ph + 23.0F);
      float kick = fit * Mth.sin(age * 1.6F + ph);
      m.rightLeg.xRot += lk * (0.55F * lr + 0.35F * kick);
      m.leftLeg.xRot += lk * (0.55F * ll - 0.35F * kick);
      m.rightLeg.zRot = m.rightLeg.zRot + lk * 0.16F * Math.abs(lr);
      m.leftLeg.zRot = m.leftLeg.zRot - lk * 0.16F * Math.abs(ll);
   }
}
