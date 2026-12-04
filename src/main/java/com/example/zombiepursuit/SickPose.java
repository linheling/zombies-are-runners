package com.example.zombiepursuit;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.Arrays;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.monster.Zombie;

public final class SickPose {
   private static final int N = 16;
   private static final int BODY_X = 0;
   private static final int BODY_Y = 1;
   private static final int BODY_Z = 2;
   private static final int HEAD_X = 3;
   private static final int HEAD_Y = 4;
   private static final int HEAD_Z = 5;
   private static final int R_ARM = 6;
   private static final int L_ARM = 9;
   private static final int R_LEG_X = 12;
   private static final int L_LEG_X = 13;
   private static final int R_LEG_Z = 14;
   private static final int L_LEG_Z = 15;
   private static final float HIP = 12.0F;
   private static final Map<Zombie, SickPose.S> MAP = new WeakHashMap<>();

   private SickPose() {
   }

   private static float k(float dt, float tau) {
      return 1.0F - (float)Math.exp((double)(-dt / tau));
   }

   private static SickPose.S tick(Zombie z, float age) {
      SickPose.S s = MAP.get(z);
      boolean first = false;
      if (s == null) {
         first = true;
         s = new SickPose.S();
         int h = z.getUUID().hashCode();
         s.phase = (float)(h >>> 5 & 1023) / 1023.0F * (float) (Math.PI * 2);
         s.dragRight = (h >>> 2 & 1) == 1;
         s.sev = 0.75F + (float)(h >>> 12 & 0xFF) / 255.0F * 0.6F;
         int h2 = h * -1640531535;
         s.runStyle = (h2 >>> 4) % 7;
         if (s.runStyle >= 2) {
            s.runStyle++;
         }

         s.idleStyle = (h2 >>> 20) % 6;
         s.lastAge = age;
         MAP.put(z, s);
      } else if (s.lastAge == age) {
         return s;
      }

      float dt = first ? 10.0F : Mth.clamp(age - s.lastAge, 0.0F, 4.0F);
      s.lastAge = age;
      if (z.deathTime <= 0 && z.isAlive()) {
         int type = ZombieSickness.type(z);
         int variant = ZombieSickness.variant(z);
         float raw = ZombieSickness.progress(z);
         float wantChase = ZombiePursuitEvents.isChasing(z) ? 1.0F : 0.0F;
         s.chase = s.chase + (wantChase - s.chase) * k(dt, 4.0F);
         boolean downType = type == 4 || type == 6;
         float wantLie = downType ? raw : 0.0F;
         s.lie = s.lie + (wantLie - s.lie) * k(dt, downType ? 1.5F : 3.0F);
         float rawG = downType ? ZombieSickness.aux(z) : 0.0F;
         s.g = s.g + (rawG - s.g) * k(dt, 1.5F);
         if (first) {
            s.lie = wantLie;
            s.g = rawG;
         }

         if (downType) {
            s.lieKind = type;
         }

         updateLying(s, type);
         if (type != 0) {
            if (type != s.type) {
               s.type = type;
               s.p = raw;
               if (s.w < 0.05F) {
                  s.chInit = false;
               }
            }

            s.p = s.p + (raw - s.p) * k(dt, 2.0F);
            target(type, variant, s.p, age, s.phase, s.tgt, s);
            if (!s.chInit) {
               System.arraycopy(s.tgt, 0, s.ch, 0, 16);
               s.chInit = true;
            } else {
               float kc = k(dt, 2.2F);

               for (int i = 0; i < 16; i++) {
                  s.ch[i] = s.ch[i] + (s.tgt[i] - s.ch[i]) * kc;
               }
            }

            float wantW;
            if (downType) {
               float fadeIn = type == 4 ? 0.18F : 0.55F;
               float inW = (variant & 4) != 0 ? 1.0F : ZombieSickness.smooth(s.lie / fadeIn);
               wantW = Math.min(inW, ZombieSickness.smooth((1.0F - s.g) / 0.1F));
            } else {
               float in = (variant & 4) != 0 ? 1.0F : ZombieSickness.smooth(s.p / 0.14F);
               float out = (variant & 2) != 0 ? 1.0F : ZombieSickness.smooth((1.0F - s.p) / 0.16F);
               wantW = Math.min(in, out);
            }

            s.w = s.w + (wantW - s.w) * k(dt, 2.5F);
         } else {
            s.type = 0;
            s.w = s.w + (0.0F - s.w) * k(dt, 3.0F);
            if (s.w < 0.01F) {
               s.w = 0.0F;
               s.chInit = false;
            }
         }

         return s;
      } else {
         return s;
      }
   }

   private static float seg(float x, float a, float b) {
      return ZombieSickness.smooth((x - a) / (b - a));
   }

   private static float gauss(float x, float c, float w) {
      float d = (x - c) / w;
      return (float)Math.exp((double)(-d * d));
   }

   private static void updateLying(SickPose.S s, int type) {
      float th = 0.0F;
      float roll = 0.0F;
      float roll01 = 0.0F;
      float crawlLeg = 0.0F;
      float sit = 0.0F;
      float sink = 0.0F;
      boolean descent = false;
      boolean lying = false;
      if (s.lieKind == 4) {
         lying = type == 4 || s.lie > 0.01F;
         if (type == 4 && s.g > 0.002F) {
            float g = s.g;
            roll01 = seg(g, 0.02F, 0.22F);
            th = ZombieSickness.riseTheta(g);
            roll = 180.0F * roll01;
            crawlLeg = ZombieSickness.crawlLeg(g, th);
         } else {
            float d = s.lie;
            th = 90.0F * seg(d, 0.4F, 0.88F);
            if (type == 4) {
               sink = seg(d, 0.0F, 0.4F);
               descent = true;
            }
         }
      } else if (s.lieKind == 6) {
         lying = false;
         sit = type == 6 ? s.lie * (1.0F - seg(s.g, 0.12F, 0.62F)) : s.lie;
      }

      s.lying = lying;
      s.theta = lying ? th : 0.0F;
      s.roll = roll;
      float thRad = th * (float) (Math.PI / 180.0);
      s.lift = ZombieSickness.riseLift(th, crawlLeg, roll01);
      s.legRel = lying ? crawlLeg : 0.0F;
      float shoulderY = s.lift + 1.375F * Mth.cos(thRad);
      s.reach = shoulderY < 0.75F ? (float)Math.acos((double)(shoulderY / 0.75F)) : 0.0F;
      s.sitAmt = sit;
      s.sink = sink;
      s.descent = descent;
      if (type == 0 && s.lie < 0.002F) {
         s.lieKind = 0;
      }
   }

   public static boolean lyingTransform(Zombie z, PoseStack ps, float age, float rotationYaw) {
      SickPose.S s = tick(z, age);
      if (!s.lying && s.sitAmt < 0.003F) {
         s.yawRef = rotationYaw;
         return false;
      } else {
         ps.mulPose(Axis.YP.rotationDegrees(180.0F - rotationYaw));
         if (s.sitAmt >= 0.003F) {
            ps.translate(0.0F, -0.625F * s.sitAmt, 0.0F);
            return true;
         } else {
            if (s.g < 0.8F) {
               s.yawRef = rotationYaw;
            }

            if (s.descent) {
               float hipY = Mth.lerp(s.theta / 90.0F, 0.75F - 0.625F * s.sink, 0.22F);
               ps.translate(0.0F, hipY - 0.75F * Mth.cos(s.theta * (float) (Math.PI / 180.0)), 0.0F);
            } else {
               ps.translate(0.0F, s.lift, 0.0F);
            }

            ps.mulPose(Axis.XP.rotationDegrees(s.theta));
            ps.mulPose(Axis.YP.rotationDegrees(s.roll + (rotationYaw - s.yawRef)));
            return true;
         }
      }
   }

   private static void blendArm(float[] o, boolean right, float x, float yIn, float zIn, float t) {
      int b = right ? 6 : 9;
      o[b] = Mth.lerp(t, o[b], x);
      o[b + 1] = Mth.lerp(t, o[b + 1], right ? -yIn : yIn);
      o[b + 2] = Mth.lerp(t, o[b + 2], right ? -zIn : zIn);
   }

   private static void arm(float[] o, boolean right, float x, float y, float zr) {
      int b = right ? 6 : 9;
      o[b] = x;
      o[b + 1] = y;
      o[b + 2] = zr;
   }

   private static void armIn(float[] o, boolean right, float x, float yIn, float zIn) {
      arm(o, right, x, right ? -yIn : yIn, right ? -zIn : zIn);
   }

   private static void armOut(float[] o, boolean right, float x, float yOut, float zOut) {
      arm(o, right, x, right ? yOut : -yOut, right ? zOut : -zOut);
   }

   private static void leg(float[] o, boolean right, float x, float zOut) {
      if (right) {
         o[12] = x;
         o[14] = zOut;
      } else {
         o[13] = x;
         o[15] = -zOut;
      }
   }

   private static void target(int type, int variant, float p, float age, float ph, float[] o, SickPose.S st) {
      Arrays.fill(o, 0.0F);
      float sg = (variant & 1) != 0 ? -1.0F : 1.0F;
      float shiver = 0.012F * Mth.sin(age * 2.3F + ph);
      switch (type) {
         case 1:
            float cramp = (float)Math.pow((double)Math.max(0.0F, Mth.sin(age * 0.16F + ph)), 6.0);
            o[0] = 0.5F + 0.1F * cramp;
            o[1] = 0.1F * sg * Mth.sin(age * 0.05F + ph);
            o[2] = 0.06F * sg + shiver;
            o[3] = 0.3F + 0.05F * Mth.sin(age * 0.1F + ph);
            o[4] = 0.18F * sg;
            o[5] = 0.06F * sg;
            armIn(o, true, -0.22F - 0.06F * cramp, 0.25F, 0.55F);
            armIn(o, false, -0.22F - 0.06F * cramp, 0.25F, 0.55F);
            leg(o, true, -0.18F, 0.07F);
            leg(o, false, 0.12F, 0.07F);
            break;
         case 2: {
            float tremor = Mth.sin(age * 1.3F + ph) * 0.04F;
            o[0] = -0.22F + 0.04F * Mth.sin(age * 0.11F + ph);
            o[1] = 0.12F * Mth.sin(age * 0.07F + ph);
            o[2] = 0.05F * Mth.sin(age * 0.06F + ph) + shiver;
            o[3] = -0.4F + 0.04F * Mth.sin(age * 0.13F + ph * 2.0F);
            o[4] = 0.35F * Mth.sin(age * 0.09F + ph);
            o[5] = 0.12F * sg;
            armIn(o, true, -2.3F + tremor, 0.5F, 0.05F);
            armIn(o, false, -2.3F - tremor, 0.5F, 0.05F);
            leg(o, true, 0.2F, 0.1F);
            leg(o, false, -0.28F, 0.1F);
            break;
         }
         case 3:
            boolean rightOnWall = sg > 0.0F;
            o[0] = 0.38F + 0.05F * Mth.sin(age * 0.12F + ph);
            o[2] = 0.03F * sg + shiver;
            o[3] = 0.45F + 0.05F * Mth.sin(age * 0.1F + ph);
            o[5] = 0.05F * sg;
            armOut(o, rightOnWall, -1.28F, 0.0F, 0.08F);
            armIn(o, !rightOnWall, -0.22F, 0.25F, 0.55F);
            leg(o, true, -0.2F, 0.08F);
            leg(o, false, 0.16F, 0.08F);
            break;
         case 4: {
            float g = st.g;
            float conv = (float)Math.pow((double)Math.max(0.0F, Mth.sin(age * 0.21F + ph * 3.0F)), 10.0);
            float flop = Mth.sin(age * 0.16F + ph);
            boolean reachRight = sg > 0.0F;
            float idle = 1.0F - seg(g, 0.0F, 0.05F);
            float roll01 = seg(g, 0.02F, 0.22F);
            float reach = Mth.sin((float) Math.PI * Mth.clamp((g - 0.02F) / 0.2F, 0.0F, 1.0F));
            float prone = roll01 * (1.0F - seg(g, 0.28F, 0.42F));
            float planted = seg(g, 0.22F, 0.32F) * (1.0F - seg(g, 0.5F, 0.62F));
            float hunch = seg(g, 0.58F, 0.78F) * (1.0F - seg(g, 0.94F, 1.0F));
            float sway = Mth.sin(age * 0.11F + ph) * seg(g, 0.3F, 0.4F) * (1.0F - seg(g, 0.5F, 0.58F));
            float thRad = st.theta * (float) (Math.PI / 180.0);
            float tremor = 0.05F * Mth.sin(age * 0.85F + ph) * planted;
            float pDown = st.lie;
            float sitW = seg(pDown, 0.0F, 0.4F) * (1.0F - seg(pDown, 0.45F, 0.88F));
            float flatW = seg(pDown, 0.5F, 0.95F);
            float dead = idle * flatW;
            boolean bigRight = sg > 0.0F;
            float sa = (age + ph * 90.0F) / 520.0F;
            int slot = (int)Math.floor((double)sa);
            float sx = sa - (float)slot;
            float stir = hash((float)slot * 3.1F + ph) < 0.6F ? seg(sx, 0.08F, 0.3F) * (1.0F - seg(sx, 0.45F, 0.72F)) : 0.0F;
            stir *= dead;
            int which = (int)(hash((float)slot * 7.7F + ph * 1.9F) * 5.0F);
            float stirDir = hash((float)slot * 1.3F + ph) < 0.5F ? 1.0F : -1.0F;
            float stirArmR = which == 0 ? stir : 0.0F;
            float stirArmL = which == 1 ? stir : 0.0F;
            float stirHead = which == 2 ? stir : 0.0F;
            float stirLegR = which == 3 ? stir : 0.0F;
            float stirLegL = which == 4 ? stir : 0.0F;
            o[0] = idle * (0.03F * Mth.sin(age * 0.1F + ph) * (1.0F - flatW) + 0.3F * sitW) - 0.1F * planted + 0.62F * hunch;
            o[1] = idle * 0.05F * conv * sg * (1.0F - flatW) + 0.14F * sg * dead;
            o[2] = idle * 0.02F * conv * (1.0F - flatW) + 0.09F * sg * dead;
            o[3] = -0.2F * (1.0F - roll01) - 0.1F * roll01 - 0.5F * planted * (1.0F - hunch) + 0.38F * hunch + idle * 0.45F * sitW - 0.12F * stirHead;
            o[4] = idle * 0.55F * Mth.sin(age * 0.05F + ph) * (1.0F - flatW) * (1.0F - 0.5F * sitW)
               + 0.95F * sg * prone
               + 0.2F * Mth.sin(age * 0.07F + ph) * planted
               + 0.75F * sg * dead
               + 0.55F * stirDir * stirHead;
            o[5] = 0.1F * sg * prone + 0.22F * sg * dead;
            float armRestX = Mth.lerp(sitW, 0.25F, -0.75F);
            float rX = Mth.lerp(flatW, armRestX, bigRight ? 0.3F : -0.2F) - 0.65F * stirArmR;
            float lX = Mth.lerp(flatW, armRestX, bigRight ? -0.2F : 0.3F) - 0.65F * stirArmL;
            float rZ = Mth.lerp(flatW, 0.15F, bigRight ? 1.15F : 0.55F) + 0.25F * stirArmR;
            float lZ = Mth.lerp(flatW, 0.15F, bigRight ? 0.55F : 1.15F) + 0.25F * stirArmL;
            armOut(o, true, rX, 0.1F, rZ);
            armOut(o, false, lX, 0.1F, lZ);
            blendArm(o, reachRight, -0.4F - 1.5F * reach, 0.6F * reach, 0.5F * reach, seg(g, 0.0F, 0.06F));
            blendArm(o, !reachRight, -0.3F, 0.0F, -0.3F, seg(g, 0.0F, 0.08F));
            blendArm(o, reachRight, -0.35F, 0.0F, -0.3F, seg(g, 0.18F, 0.26F));

            for (int a = 0; a < 2; a++) {
               boolean right = a == 0;
               float swayArm = (right ? sway : -sway) * 0.1F;
               blendArm(o, right, -thRad - st.reach - 0.05F + (right ? tremor : -tremor) + swayArm, 0.0F, -0.16F, planted);
               blendArm(o, right, -0.42F, 0.1F, 0.05F, seg(g, 0.6F, 0.78F));
            }

            float lr = -1.45F * sitW + (1.0F - sitW) * 0.04F - 0.45F * stirLegR;
            float ll = -1.38F * sitW + (1.0F - sitW) * 0.06F - 0.45F * stirLegL;
            float zr = Mth.lerp(flatW, 0.14F, 0.34F);
            lr = Mth.lerp(seg(g, 0.0F, 0.05F), lr, reachRight ? -0.9F * reach : 0.05F);
            ll = Mth.lerp(seg(g, 0.0F, 0.05F), ll, reachRight ? 0.05F : -0.9F * reach);
            float crawl = seg(g, 0.2F, 0.3F);
            lr = Mth.lerp(crawl, lr, -st.legRel * 0.95F);
            ll = Mth.lerp(crawl, ll, -st.legRel * 1.05F);
            zr = Mth.lerp(crawl, zr, 0.12F);
            lr -= 0.2F * hunch;
            ll += 0.1F * hunch;
            leg(o, true, lr, zr);
            leg(o, false, ll, zr);
            o[14] += dead * (bigRight ? 0.16F : -0.08F);
            o[15] -= dead * (bigRight ? -0.08F : 0.16F);
            break;
         }
         case 5:
            float heave = ZombieSickness.retchPulse(p);
            float spew = ZombieSickness.spewAmount(p);
            float convulse = spew * 0.06F * Mth.sin(age * 1.1F);
            o[0] = 0.62F + 0.19999999F * Math.max(spew, heave * 0.6F) + convulse;
            o[1] = 0.04F * Mth.sin(age * 0.9F + ph) * spew;
            o[2] = 0.03F * sg;
            o[3] = 0.1F + 0.18F * spew + 0.22F * heave;
            armOut(o, true, 0.55F + 0.1F * heave, 0.0F, 0.12F);
            armOut(o, false, 0.55F + 0.1F * heave, 0.0F, 0.12F);
            leg(o, true, -0.1F, 0.14F);
            leg(o, false, 0.06F, 0.14F);
            break;
         case 6:
            float g = st.g;
            float sitAmt = st.sitAmt;
            float hold = 1.0F - seg(g, 0.0F, 0.05F);
            float lean = seg(g, 0.08F, 0.4F) * (1.0F - seg(g, 0.6F, 0.8F));
            float hunch = seg(g, 0.55F, 0.75F) * (1.0F - seg(g, 0.92F, 1.0F));
            float sway = Mth.sin(age * 0.07F + ph);
            o[0] = 0.12F * sitAmt + 0.55F * lean + 0.6F * hunch + hold * 0.03F * sway;
            o[1] = hold * 0.06F * sg * Mth.sin(age * 0.04F + ph);
            o[2] = 0.04F * sg * sitAmt;
            o[3] = 0.42F * sitAmt * hold + 0.2F * lean + 0.3F * hunch;
            o[4] = hold * 0.4F * Mth.sin(age * 0.045F + ph * 2.0F);
            o[5] = 0.08F * sg * sitAmt * hold;
            float restX = -0.75F * sitAmt;

            for (int a = 0; a < 2; a++) {
               boolean right = a == 0;
               blendArm(o, right, restX, 0.15F, 0.1F, 1.0F);
               blendArm(o, right, -1.45F + 0.05F * Mth.sin(age * 0.8F + ph) * lean, 0.0F, -0.2F, lean);
               blendArm(o, right, -0.42F, 0.1F, 0.05F, hunch);
            }

            leg(o, true, -1.5F * sitAmt, 0.14F * sitAmt);
            leg(o, false, -1.38F * sitAmt, 0.14F * sitAmt);
      }
   }

   private static boolean solidSide(Zombie z, float rx, float rz, float dist) {
      double px = z.getX() + (double)(rx * dist);
      double pz = z.getZ() + (double)(rz * dist);
      BlockPos p = BlockPos.containing(px, z.getY() + 1.0, pz);
      return StructureProbe.solidAt(z.level(), p);
   }

   private static void walkEvents(SickPose.S s, Zombie z, float amt, float age) {
      float dt;
      if (!s.evInit) {
         s.evInit = true;
         dt = 10.0F;
      } else {
         dt = Mth.clamp(age - s.evAge, 0.0F, 4.0F);
      }

      s.evAge = age;
      boolean ok = (Boolean)ZombiePursuitConfig.ENABLE_SICK_ZOMBIES.get()
         && s.chase < 0.2F
         && s.w < 0.05F
         && z.isAlive()
         && z.onGround()
         && !z.isInWater()
         && !z.isOnFire()
         && z.hurtTime <= 0
         && !z.isBaby();
      float walkF = Mth.clamp((amt - 0.08F) / 0.2F, 0.0F, 1.0F);
      float off = s.phase * 30.0F;
      float sl = (age + off) / 170.0F;
      int slot = (int)Math.floor((double)sl);
      float inS = sl - (float)slot;
      boolean hgOn = hash((float)slot * 2.3F + s.phase) < 0.4F && inS > 0.1F && inS < 0.45F;
      if (s.hg < 0.05F) {
         s.hgRight = hash((float)slot * 1.7F + s.phase * 2.0F) < 0.5F;
      }

      float hgT = ok && hgOn ? walkF : 0.0F;
      s.hg = s.hg + (hgT - s.hg) * k(dt, 6.0F);
      if (age < s.wallAge || age - s.wallAge >= 5.0F) {
         s.wallAge = age;
         float yaw = (float)Math.toRadians((double)z.yBodyRot);
         float rx = -Mth.cos(yaw);
         float rz = -Mth.sin(yaw);
         s.wallR = solidSide(z, rx, rz, 0.85F);
         s.wallL = solidSide(z, -rx, -rz, 0.85F);
      }

      float sl2 = (age + off * 1.3F) / 110.0F;
      int slot2 = (int)Math.floor((double)sl2);
      float inS2 = sl2 - (float)slot2;
      boolean wlOn = hash((float)slot2 * 3.1F + s.phase) < 0.55F && inS2 > 0.08F && inS2 < 0.8F;
      boolean has = s.wallR || s.wallL;
      if (s.wl < 0.05F || (s.wlRight ? !s.wallR : !s.wallL)) {
         s.wlRight = s.wallR && (!s.wallL || hash((float)slot2 * 1.3F + s.phase) < 0.5F);
      }

      float wlT = ok && wlOn && has && s.hg < 0.3F && ZombiePursuitConfig.ENABLE_SICK_WALL_LEAN.get() ? walkF : 0.0F;
      s.wl = s.wl + (wlT - s.wl) * k(dt, 7.0F);
   }

   private static float wob(float t, float seed) {
      return 0.62F * Mth.sin(t + seed) + 0.28F * Mth.sin(t * 1.55F + seed * 2.1F) + 0.1F * Mth.sin(t * 2.2F + seed * 0.7F);
   }

   private static float heavy(float x) {
      return Math.signum(x) * (float)Math.pow((double)Math.abs(x), 0.65);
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
      float u = Mth.clamp(f * 4.0F, 0.0F, 1.0F);
      u = u * u * (3.0F - 2.0F * u);
      return Mth.lerp(u, a, b);
   }

   private static void loco(SickPose.S s, float limbSwing, float amt, float age, float[] d) {
      Arrays.fill(d, 0.0F);
      s.liftR = 0.0F;
      s.liftL = 0.0F;
      s.bob = 0.0F;
      float ph = s.phase;
      float sev = s.sev;
      float swing = limbSwing * 0.6662F;
      float half = limbSwing * 0.3331F;
      float sway = Mth.sin(half + ph);
      float twist = Mth.cos(half + ph);
      float calm = 1.0F - s.chase;
      float chase = s.chase;
      float vArmR = Mth.cos(swing + (float) Math.PI) * amt;
      float vArmL = Mth.cos(swing) * amt;
      float vLegR = Mth.cos(swing) * 1.4F * amt;
      float vLegL = Mth.cos(swing + (float) Math.PI) * 1.4F * amt;
      float dtG = 0.0F;
      if (!s.gaitInit) {
         s.gait = swing;
         s.gaitInit = true;
      } else {
         dtG = Mth.clamp(age - s.gaitAge, 0.0F, 4.0F);
      }

      s.gaitAge = age;
      float hitch = (float)Math.pow((double)Math.max(0.0F, Mth.sin(age * 0.071F + ph * 2.0F)), 10.0);
      float cad = Math.max(0.5F, 1.65F * (1.0F + 0.2F * wob(age * 0.11F, ph)) - 0.5F * hitch);
      s.gait += dtG * amt * 0.6662F * cad;
      float gp = s.gait;
      float sg = Mth.sin(gp);
      float breath = Mth.sin(age * 0.14F + ph);
      float sp = (float)Math.pow((double)Math.max(0.0F, Mth.sin(age * 0.043F + ph * 3.0F)), 40.0) * (0.65F + 0.35F * Mth.sin(age * 1.0F));
      float idle = 1.0F - Math.min(1.0F, amt * 2.5F);
      d[0] += calm * (0.11F + 0.02F * breath + 0.1F * amt * sev + 0.05F * Math.abs(sg) * amt * sev + 0.2F * sp);
      d[1] += calm * (0.1F * wob(age * 0.031F, ph + 1.0F) * (0.5F + idle) + Mth.cos(gp) * 0.1F * amt * sev);
      d[2] += calm * (0.06F * wob(age * 0.027F, ph + 2.0F) * (0.5F + idle) + sg * 0.15F * amt * sev);
      d[3] += calm * (0.3F + 0.05F * wob(age * 0.04F, ph + 3.0F) + 0.04F * Mth.cos(2.0F * gp) * amt + 0.22F * sp);
      d[4] += calm * 0.12F * wob(age * 0.027F, ph + 4.0F) * (1.0F - amt * 0.6F);
      d[5] += calm * (0.08F * wob(age * 0.03F, ph + 5.0F) - sg * 0.08F * amt * sev);
      float armR = -0.13F - Mth.cos(gp - 0.7F) * 0.3F * amt + 0.04F * wob(age * 0.05F, ph + 6.0F);
      float armL = -0.13F + Mth.cos(gp - 0.7F) * 0.3F * amt + 0.04F * wob(age * 0.05F, ph + 7.0F);
      float clutch = Mth.clamp((sev - 0.9F) / 0.3F, 0.0F, 1.0F) * idle;
      float clutchY = 0.38F * clutch;
      boolean clutchRight = !s.dragRight;
      d[6] += calm * ((clutchRight ? Mth.lerp(clutch, armR, -0.55F) : armR) - vArmR);
      d[9] += calm * ((!clutchRight ? Mth.lerp(clutch, armL, -0.55F) : armL) - vArmL);
      d[7] += calm * (clutchRight ? -clutchY : 0.0F);
      d[10] += calm * (!clutchRight ? clutchY : 0.0F);
      d[8] += calm * (0.14F + 0.05F * wob(age * 0.07F, ph + 8.0F) - 0.1F * sp);
      d[11] += calm * (-0.14F - 0.05F * wob(age * 0.083F, ph + 9.0F) + 0.1F * sp);
      float shR = heavy(Mth.cos(s.dragRight ? gp - 0.55F : gp));
      float shL = heavy(Mth.cos((s.dragRight ? gp : gp - 0.55F) + (float) Math.PI));
      float stepAmt = Math.min(1.0F, amt * 1.8F);
      float legR = 0.72F * shR * stepAmt * (s.dragRight ? 0.55F : 1.0F);
      float legL = 0.72F * shL * stepAmt * (s.dragRight ? 1.0F : 0.55F);
      d[12] += calm * (legR - vLegR);
      d[13] += calm * (legL - vLegL);
      d[14] += calm * (0.05F + 0.03F * sg) * amt;
      d[15] += calm * (-0.05F + 0.03F * sg) * amt;
      s.liftR = s.liftR + calm * Math.max(0.0F, -Mth.cos(s.dragRight ? gp - 0.55F : gp)) * 1.3F * stepAmt * (s.dragRight ? 0.5F : 1.0F);
      s.liftL = s.liftL
         + calm * Math.max(0.0F, -Mth.cos((s.dragRight ? gp : gp - 0.55F) + (float) Math.PI)) * 1.3F * stepAmt * (s.dragRight ? 1.0F : 0.5F);
      s.bob = s.bob + calm * (0.45F * Mth.cos(2.0F * gp) * stepAmt + 0.2F * breath);
      float idleW = calm * Mth.clamp(1.0F - amt * 3.0F, 0.0F, 1.0F);
      if (idleW > 0.001F && s.idleStyle != 0) {
         float br = Mth.sin(age * 0.12F + ph);
         float slow = wob(age * 0.03F, ph + 12.0F);
         float tbY = 0.0F;
         float tbZ = 0.0F;
         float thY = 0.0F;
         float thZ = 0.0F;
         float ry = 0.0F;
         float ly = 0.0F;
         float tb;
         float th;
         float rx;
         float rz;
         float lx;
         float lz;
         switch (s.idleStyle) {
            case 1:
               tb = 0.55F + 0.02F * br;
               th = 0.45F;
               thY = 0.1F * slow;
               rx = 0.12F + 0.05F * Mth.sin(age * 0.05F + ph);
               rz = 0.06F;
               lx = 0.12F + 0.05F * Mth.sin(age * 0.05F + ph + 1.7F);
               lz = -0.06F;
               break;
            case 2:
               tb = 0.16F;
               tbZ = 0.1F * Mth.sin(age * 0.04F + ph);
               tbY = 0.08F * slow;
               th = 0.22F;
               thZ = 0.28F * Mth.sin(age * 0.04F + ph + 0.8F);
               thY = 0.15F * slow;
               rx = 0.05F + 0.1F * Mth.sin(age * 0.04F + ph + 0.6F);
               rz = 0.1F + 0.1F * Mth.sin(age * 0.04F + ph);
               lx = 0.05F + 0.1F * Mth.sin(age * 0.04F + ph + 2.2F);
               lz = -0.1F - 0.1F * Mth.sin(age * 0.04F + ph);
               break;
            case 3:
               float sd = s.dragRight ? 1.0F : -1.0F;
               float tw = (float)Math.pow((double)Math.max(0.0F, Mth.sin(age * 0.09F + ph * 2.0F)), 20.0);
               tb = 0.18F + 0.02F * br;
               tbY = 0.05F * slow;
               tbZ = -0.09F * sd;
               th = 0.14F + 0.04F * br;
               thZ = 0.7F * sd + 0.1F * tw * sd;
               thY = 0.12F * slow + 0.3F * tw * sd;
               rx = sd > 0.0F ? 0.14F : 0.02F;
               rz = 0.1F;
               lx = sd > 0.0F ? 0.02F : 0.14F;
               lz = -0.1F;
               break;
            case 4:
               tb = 0.3F + 0.02F * br;
               th = 0.3F;
               thY = 0.12F * slow;
               rx = -0.95F;
               ry = -0.85F;
               rz = -0.2F;
               lx = -0.85F;
               ly = 0.85F;
               lz = 0.2F;
               break;
            default:
               tb = 0.26F + 0.03F * br;
               th = 0.42F;
               thY = 0.18F * slow;
               tbZ = 0.05F * Mth.sin(age * 0.035F + ph);
               rx = 0.06F + 0.04F * Mth.sin(age * 0.05F + ph);
               rz = 0.08F;
               lx = 0.06F + 0.04F * Mth.sin(age * 0.05F + ph + 1.9F);
               lz = -0.08F;
         }

         d[0] = Mth.lerp(idleW, d[0], tb);
         d[1] = Mth.lerp(idleW, d[1], tbY);
         d[2] = Mth.lerp(idleW, d[2], tbZ);
         d[3] = Mth.lerp(idleW, d[3], th);
         d[4] = Mth.lerp(idleW, d[4], thY);
         d[5] = Mth.lerp(idleW, d[5], thZ);
         d[6] = Mth.lerp(idleW, d[6], rx - vArmR);
         d[7] = Mth.lerp(idleW, d[7], ry);
         d[8] = Mth.lerp(idleW, d[8], rz);
         d[9] = Mth.lerp(idleW, d[9], lx - vArmL);
         d[10] = Mth.lerp(idleW, d[10], ly);
         d[11] = Mth.lerp(idleW, d[11], lz);
      }

      float hgw = s.hg * calm;
      if (hgw > 0.001F) {
         boolean r = s.hgRight;
         int a = r ? 6 : 9;
         float cur = (r ? vArmR : vArmL) + d[a];
         d[a] += hgw * (-2.15F + 0.06F * wob(age * 0.3F, ph + 11.0F) - cur);
         d[a + 1] = d[a + 1] + hgw * ((r ? -0.5F : 0.5F) - d[a + 1]);
         d[a + 2] = d[a + 2] + hgw * ((r ? -0.05F : 0.05F) - d[a + 2]);
         d[3] += hgw * 0.1F;
         d[5] += hgw * (r ? 0.14F : -0.14F);
         d[0] += hgw * 0.08F;
         d[2] += hgw * 0.03F * Mth.sin(age * 0.8F + ph);
      }

      float wlw = s.wl * calm;
      if (wlw > 0.001F) {
         boolean r = s.wlRight;
         int a = r ? 6 : 9;
         float cur = (r ? vArmR : vArmL) + d[a];
         d[a] += wlw * (-0.3F + 0.12F * Mth.cos(gp) - cur);
         d[a + 1] = d[a + 1] + wlw * (0.0F - d[a + 1]);
         d[a + 2] = d[a + 2] + wlw * ((r ? 1.3F : -1.3F) - d[a + 2]);
         d[2] += wlw * (r ? -0.1F : 0.1F);
         d[0] += wlw * 0.04F;
         d[5] += wlw * (r ? -0.06F : 0.06F);
      }

      if (chase > 0.001F) {
         float speed = Math.min(1.0F, amt * 1.25F);
         float run = chase * speed;
         float cs = FreshStyle.skew(swing, 3.0F);
         float sn = Mth.sin(swing);
         float jt = swing + 0.3F * Mth.sin(2.0F * swing + ph);
         float stomp = (float)Math.pow((double)Math.abs(Mth.sin(jt)), 3.0);
         float shake = 0.5F * Mth.sin(age * 2.9F + ph) + 0.5F * Mth.sin(age * 4.3F + ph * 2.0F);
         float t1 = twitch(age * 0.3F, ph);
         float t2 = twitch(age * 0.19F, ph + 7.1F);
         float lurch = (float)Math.pow((double)Math.max(0.0F, Mth.sin(age * 0.37F + ph * 2.0F)), 14.0);
         float grab = (float)Math.pow((double)Math.max(0.0F, Mth.sin(age * 0.21F + ph * 5.0F)), 4.0);
         float rageSign = Math.signum(t2 == 0.0F ? 1.0F : t2);
         float kneeLift = 0.0F;
         float legScaleL = 1.0F;
         float legScaleR = 1.0F;
         float pump;
         float bias;
         float armOut;
         float armIn;
         float roll;
         float headTilt;
         float lurchPitch;
         float wild;
         float lean;
         float legAmp;
         switch (s.runStyle) {
            case 0:
               lean = 0.26F;
               legAmp = 1.35F;
               pump = 1.0F;
               bias = -0.75F;
               armOut = 0.06F;
               armIn = 0.1F;
               roll = 0.05F;
               headTilt = 0.04F;
               lurchPitch = 0.05F;
               wild = 0.35F;
               kneeLift = 0.25F;
               break;
            case 1:
               lean = 0.34F;
               legAmp = 1.25F;
               pump = 1.05F;
               bias = -0.7F;
               armOut = 0.08F;
               armIn = 0.06F;
               roll = 0.09F;
               headTilt = 0.09F;
               lurchPitch = 0.07F;
               wild = 0.5F;
               kneeLift = 0.15F;
               break;
            case 2:
            default:
               lean = 0.27F;
               legAmp = 1.3F;
               pump = 0.95F;
               bias = -0.72F;
               armOut = 0.2F;
               armIn = 0.0F;
               roll = 0.06F;
               headTilt = 0.05F;
               lurchPitch = 0.05F;
               wild = 0.4F;
               kneeLift = 0.2F;
               break;
            case 3:
               lean = 0.3F;
               legAmp = 1.2F;
               pump = 0.9F;
               bias = -0.65F;
               armOut = 0.1F;
               armIn = 0.04F;
               roll = 0.1F;
               headTilt = 0.14F;
               lurchPitch = 0.08F;
               wild = 0.6F;
               kneeLift = 0.1F;
               break;
            case 4:
               lean = 0.22F;
               legAmp = 1.3F;
               pump = 0.95F;
               bias = -0.8F;
               armOut = 0.05F;
               armIn = 0.1F;
               roll = 0.04F;
               headTilt = 0.05F;
               lurchPitch = 0.04F;
               wild = 0.4F;
               kneeLift = 0.3F;
               break;
            case 5:
               lean = 0.28F;
               legAmp = 1.25F;
               pump = 1.0F;
               bias = -0.7F;
               armOut = 0.08F;
               armIn = 0.05F;
               roll = 0.12F;
               headTilt = 0.08F;
               lurchPitch = 0.06F;
               wild = 0.6F;
               kneeLift = 0.15F;
               if (s.dragRight) {
                  legScaleR = 0.88F;
               } else {
                  legScaleL = 0.88F;
               }
               break;
            case 6:
               lean = 0.28F;
               legAmp = 1.3F;
               pump = 1.0F;
               bias = -0.75F;
               armOut = 0.06F;
               armIn = 0.08F;
               roll = 0.06F;
               headTilt = 0.06F;
               lurchPitch = 0.05F;
               wild = 0.45F;
               kneeLift = 0.2F;
         }

         shake *= wild * 0.45F;
         t1 *= wild * 0.5F;
         t2 *= wild * 0.5F;
         lurch *= wild * 0.6F;
         grab = 0.0F;
         float heave = 0.5F + 0.5F * Mth.sin(age * 0.85F + ph);
         d[0] += chase * speed * 0.035F * heave;
         d[3] += chase * speed * -0.02F * heave;
         float bodyTwist = cs * 0.18F * amt;
         d[0] += run * lean + chase * (0.06F * stomp + lurchPitch * lurch);
         d[1] += chase * (bodyTwist + 0.05F * t2 * speed);
         d[2] += chase * (sn * roll * amt + 0.02F * shake * speed);
         d[3] += run * -0.5F * lean + chase * (0.03F * shake - 0.08F * lurch);
         d[4] += chase * (-bodyTwist * 0.85F + 0.12F * t1 * (0.3F + 0.7F * speed));
         d[5] += chase * (headTilt * rageSign * (0.5F + 0.5F * grab) + 0.04F * shake);
         float ra = chase * Math.min(1.0F, amt * 1.6F);
         float rArmX = bias - cs * pump * amt + 0.04F * shake;
         float lArmX = bias + cs * pump * amt + 0.04F * shake;
         if (s.runStyle == 6) {
            float held = -1.25F + 0.05F * shake;
            if (s.dragRight) {
               rArmX = held;
               lArmX = bias + cs * pump * 1.3F * amt;
            } else {
               lArmX = held;
               rArmX = bias - cs * pump * 1.3F * amt;
            }
         }

         d[6] += ra * (rArmX - vArmR);
         d[9] += ra * (lArmX - vArmL);
         d[7] += ra * -armIn;
         d[10] += ra * armIn;
         d[8] += ra * (armOut + 0.06F * shake);
         d[11] += ra * -(armOut - 0.06F * shake);
         float sk = FreshStyle.skew(jt, 2.8F);
         float kr = -kneeLift * Math.max(0.0F, -sk) * amt;
         float kl = -kneeLift * Math.max(0.0F, sk) * amt;
         d[12] += chase * (legScaleR * legAmp * sk * amt + kr - vLegR);
         d[13] += chase * (-legScaleL * legAmp * sk * amt + kl - vLegL);
         s.liftR = s.liftR + chase * Math.max(0.0F, -sk) * 2.4F * amt;
         s.liftL = s.liftL + chase * Math.max(0.0F, sk) * 2.4F * amt;
         s.bob = s.bob + chase * speed * (0.55F * Mth.cos(2.0F * jt + 0.5F) - 0.2F);
         d[14] += chase * 0.05F * amt;
         d[15] += chase * -0.05F * amt;
      }
   }

   public static void apply(HumanoidModel<?> m, Zombie z, float limbSwing, float limbSwingAmount, float age) {
      if ((Boolean)ZombiePursuitConfig.ENABLE_MOD.get()) {
         SickPose.S s = tick(z, age);
         boolean enhanced = (Boolean)ZombiePursuitConfig.ENABLE_ENHANCED_ANIMATIONS.get();
         if (enhanced || !(s.w < 0.001F)) {
            float amt = Mth.clamp(limbSwingAmount, 0.0F, 1.0F);
            if (enhanced) {
               walkEvents(s, z, amt, age);
               loco(s, limbSwing, amt, age, s.loco);
            } else {
               Arrays.fill(s.loco, 0.0F);
            }

            float w = s.w;
            float[] c = s.ch;
            float[] l = s.loco;
            float bx = Mth.lerp(w, m.body.xRot + l[0], c[0]);
            float by = Mth.lerp(w, m.body.yRot + l[1], c[1]);
            float bz = Mth.lerp(w, m.body.zRot + l[2], c[2]);
            float look = 1.0F - 0.8F * w;
            float hx = m.head.xRot * look + Mth.lerp(w, l[3], c[3]) + bx * Mth.lerp(w, 0.5F, 1.0F);
            float hy = m.head.yRot * look + Mth.lerp(w, l[4], c[4]) + by * 0.6F;
            float hz = Mth.lerp(w, l[5], c[5]) + bz * 0.8F;
            float rax = Mth.lerp(w, m.rightArm.xRot + l[6], c[6]);
            float ray = Mth.lerp(w, m.rightArm.yRot + l[7], c[7]);
            float raz = Mth.lerp(w, m.rightArm.zRot + l[8], c[8]);
            float lax = Mth.lerp(w, m.leftArm.xRot + l[9], c[9]);
            float lay = Mth.lerp(w, m.leftArm.yRot + l[10], c[10]);
            float laz = Mth.lerp(w, m.leftArm.zRot + l[11], c[11]);
            m.rightLeg.xRot = Mth.lerp(w, m.rightLeg.xRot + l[12], c[12]);
            m.leftLeg.xRot = Mth.lerp(w, m.leftLeg.xRot + l[13], c[13]);
            m.rightLeg.zRot = Mth.lerp(w, m.rightLeg.zRot + l[14], c[14]);
            m.leftLeg.zRot = Mth.lerp(w, m.leftLeg.zRot + l[15], c[15]);
            torso(m, bx, by, bz);
            float loc = 1.0F - w;
            float bob = s.bob * loc;
            if (bob != 0.0F) {
               m.body.y += bob;
               m.head.y += bob;
               m.rightArm.y += bob;
               m.leftArm.y += bob;
            }

            m.rightLeg.y = m.rightLeg.y - s.liftR * loc;
            m.leftLeg.y = m.leftLeg.y - s.liftL * loc;
            m.head.setRotation(hx, hy, hz);
            m.hat.copyFrom(m.head);
            m.rightArm.setRotation(rax, ray, raz);
            m.leftArm.setRotation(lax, lay, laz);
         }
      }
   }

   static void torso(HumanoidModel<?> m, float rx, float ry, float rz) {
      float[] hip = rotate(rx, ry, rz, 0.0F, 12.0F, 0.0F);
      float bx = -hip[0];
      float by = 12.0F - hip[1];
      float bz = -hip[2];
      m.body.setPos(bx, by, bz);
      m.body.setRotation(rx, ry, rz);
      m.head.setPos(bx, by, bz);
      float[] r = rotate(rx, ry, rz, m.rightArm.x, m.rightArm.y, m.rightArm.z);
      m.rightArm.setPos(bx + r[0], by + r[1], bz + r[2]);
      float[] l = rotate(rx, ry, rz, m.leftArm.x, m.leftArm.y, m.leftArm.z);
      m.leftArm.setPos(bx + l[0], by + l[1], bz + l[2]);
   }

   private static float[] rotate(float rx, float ry, float rz, float x, float y, float z) {
      float cx = Mth.cos(rx);
      float sx = Mth.sin(rx);
      float y1 = y * cx - z * sx;
      float z1 = y * sx + z * cx;
      float cy = Mth.cos(ry);
      float sy = Mth.sin(ry);
      float x2 = x * cy + z1 * sy;
      float z2 = -x * sy + z1 * cy;
      float cz = Mth.cos(rz);
      float sz = Mth.sin(rz);
      float x3 = x2 * cz - y1 * sz;
      float y3 = x2 * sz + y1 * cz;
      return new float[]{x3, y3, z2};
   }

   private static final class S {
      final float[] ch = new float[16];
      final float[] tgt = new float[16];
      final float[] loco = new float[16];
      int type;
      float p;
      float w;
      float chase;
      float lie;
      float g;
      float theta;
      float roll;
      float lift;
      float legRel;
      float reach;
      float sitAmt;
      float sink;
      boolean descent;
      float yawRef;
      int lieKind;
      boolean lying;
      float lastAge;
      boolean chInit;
      float phase;
      boolean dragRight;
      float sev;
      float gait;
      float liftR;
      float liftL;
      float bob;
      float hg;
      boolean hgRight;
      float wl;
      boolean wlRight;
      boolean wallR;
      boolean wallL;
      float wallAge;
      float evAge;
      boolean evInit;
      float gaitAge;
      boolean gaitInit;
      int runStyle;
      int idleStyle;
   }
}
