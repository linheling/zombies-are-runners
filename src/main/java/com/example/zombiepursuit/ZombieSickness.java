package com.example.zombiepursuit;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Plane;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.Goal.Flag;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "zombies_are_runners",
   bus = EventBusSubscriber.Bus.GAME
)
public final class ZombieSickness {
   public static final int NONE = 0;
   public static final int STOMACH = 1;
   public static final int HEAD = 2;
   public static final int WALL = 3;
   public static final int LIE = 4;
   public static final int VOMIT = 5;
   public static final int SIT = 6;
   public static final int V_MIRROR = 1;
   public static final int V_CHAIN_NEXT = 2;
   public static final int V_CONTINUED = 4;
   public static final float[] RETCH_AT = new float[]{0.17F, 0.29F, 0.41F};
   public static final float SPEW_START = 0.47F;
   public static final float SPEW_END = 0.8F;
   public static final float VOMIT_LEAN = 0.82F;
   public static final float VOMIT_HEAD = 0.28F;
   private static final int LIE_FALL_TICKS = 90;
   private static final int LIE_GETUP_TICKS = 200;
   private static final int SIT_DOWN_TICKS = 24;
   private static final int SIT_GETUP_TICKS = 95;
   private static final float HEADROOM_G = 0.5F;
   private static final float YAW_RAMP_START = 0.88F;
   private static final double WALL_STAND_DIST = 0.88;
   private static final float LOW_LIE = 0.3F;
   /**
    * Key must stay unique across every {@link ZombieChannel} in the mod: all channels live in the same synced
    * {@code CompoundTag}, so sharing a key makes two systems overwrite each other. The climb/animation state
    * already owns {@code "DATA"} ({@link ClimbAnim#DATA}) — before this was split they collided, which made
    * {@link #canBeSick} read {@code ClimbAnim.state} off a sick zombie's own type, so every episode was stopped
    * on its first tick and no sick pose ever reached the client.
    */
   public static final ZombieChannel<Integer> DATA = ZombieChannel.counter("SICK");
   private static final Map<Zombie, ZombieSickness.State> STATES = Collections.synchronizedMap(new WeakHashMap<>());
   private static final float STAND_EYE = 1.74F;
   public static final float LOW_WIDTH = 0.8F;
   public static final float LOW_HEIGHT = 0.5F;
   public static final float LOW_EYE_HEIGHT = 0.3F;

   private ZombieSickness() {
   }

   public static float smooth(float x) {
      x = Mth.clamp(x, 0.0F, 1.0F);
      return x * x * (3.0F - 2.0F * x);
   }

   public static float retchPulse(float p) {
      float v = 0.0F;

      for (float c : RETCH_AT) {
         float d = (p - c) / 0.035F;
         v = Math.max(v, (float)Math.exp((double)(-d * d)));
      }

      return v;
   }

   public static float spewAmount(float p) {
      float in = smooth((p - 0.47F) / 0.04F);
      float out = 1.0F - smooth((p - 0.76F) / 0.04F);
      return Math.min(in, out);
   }

   private static boolean has(Zombie zombie) {
      ZombiePursuitData.Sync data = ZombiePursuitData.synced(zombie);
      return data != null && data.hasItem(DATA);
   }

   private static void ensure(Zombie zombie) {
      ZombiePursuitData.Sync data = ZombiePursuitData.synced(zombie);
      if (!data.hasItem(DATA)) {
         data.define(DATA, 0);
      }
   }

   public static int type(Zombie zombie) {
      return has(zombie) ? (Integer)ZombiePursuitData.synced(zombie).get(DATA) & 15 : 0;
   }

   public static int variant(Zombie zombie) {
      return has(zombie) ? (Integer)ZombiePursuitData.synced(zombie).get(DATA) >> 4 & 15 : 0;
   }

   public static float progress(Zombie zombie) {
      return has(zombie) ? (float)((Integer)ZombiePursuitData.synced(zombie).get(DATA) >> 8 & 0xFF) / 255.0F : 0.0F;
   }

   public static float aux(Zombie zombie) {
      return has(zombie) ? (float)((Integer)ZombiePursuitData.synced(zombie).get(DATA) >> 16 & 0xFF) / 255.0F : 0.0F;
   }

   public static float bodyHeight(Zombie zombie) {
      int t = type(zombie);
      if (t != 4 && t != 6) {
         return 0.0F;
      } else {
         float p = progress(zombie);
         float g = aux(zombie);
         if (t == 4) {
            if (g <= 0.0F) {
               if (p < 0.1F) {
                  return 0.0F;
               } else {
                  return p < 0.48F ? 1.0F : 0.5F;
               }
            } else if (p < 0.3F) {
               return 0.0F;
            } else if (g < 0.34F) {
               return 0.5F;
            } else if (g < 0.6F) {
               return 0.9F;
            } else {
               return g < 0.9F ? 1.35F : 0.0F;
            }
         } else if (p < 0.5F) {
            return 0.0F;
         } else {
            return g < 0.55F ? 1.0F : 0.0F;
         }
      }
   }

   public static float bodyWidth(Zombie zombie) {
      return bodyHeight(zombie) <= 0.51F ? 0.8F : 0.7F;
   }

   public static boolean hasEyeOverride(Zombie zombie) {
      int t = type(zombie);
      return t == 4 || t == 6;
   }

   public static float bodyEye(Zombie zombie) {
      int t = type(zombie);
      float p = progress(zombie);
      float g = aux(zombie);
      float eye = 1.74F;
      if (t == 4) {
         float th;
         float base;
         if (g <= 0.0F) {
            th = 90.0F * smooth((p - 0.4F) / 0.48F);
            float sink = smooth(p / 0.4F);
            float hip = Mth.lerp(th / 90.0F, 0.75F - 0.625F * sink, 0.22F);
            base = hip - 0.75F * Mth.cos(th * (float) (Math.PI / 180.0));
         } else {
            th = riseTheta(g);
            base = riseLift(th, crawlLeg(g, th), g >= 0.0F ? smooth((g - 0.02F) / 0.2F) : 0.0F);
         }

         float r = th * (float) (Math.PI / 180.0);
         eye = base + 1.74F * Mth.cos(r) + 0.1F * Mth.sin(r);
      } else if (t == 6) {
         float sit = p * (1.0F - smooth((g - 0.12F) / 0.5F));
         eye = 1.74F - 0.625F * sit;
      }

      eye = Math.max(eye, 0.25F);
      return zombie.isBaby() ? eye * 0.5F : eye;
   }

   public static float riseTheta(float g) {
      float th = 90.0F
         - 8.0F * smooth((g - 0.22F) / 0.14F)
         - 42.0F * smooth((g - 0.5F) / 0.24F)
         - 40.0F * smooth((g - 0.78F) / 0.17F)
         + 3.0F * (float)Math.exp((double)(-sq((g - 0.43F) / 0.03F)))
         + 4.0F * (float)Math.exp((double)(-sq((g - 0.76F) / 0.025F)));
      return Mth.clamp(th, 0.0F, 90.0F);
   }

   public static float crawlLeg(float g, float thDeg) {
      return Math.min(thDeg * (float) (Math.PI / 180.0) * 0.9F, 0.63F) * smooth((g - 0.22F) / 0.12F);
   }

   public static float riseLift(float thDeg, float crawlLeg, float roll01) {
      float r = thDeg * (float) (Math.PI / 180.0);
      float flat = (0.22F + 0.08F * Mth.sin((float) Math.PI * roll01)) * Mth.sin(r);
      float crawl = 0.75F * (Mth.cos(r - crawlLeg) - Mth.cos(r));
      return Math.max(flat, crawl);
   }

   private static float sq(float x) {
      return x * x;
   }

   public static boolean isLow(Zombie zombie) {
      return bodyHeight(zombie) > 0.0F;
   }

   public static float yawRamp(float g) {
      return 180.0F * smooth((g - 0.88F) / 0.120000005F);
   }

   public static boolean isFrozen(Mob mob) {
      if (!(mob instanceof Zombie zombie)) {
         return false;
      } else {
         ZombieSickness.State s = STATES.get(zombie);
         return s != null && s.type != 0;
      }
   }

   private static void setData(Zombie zombie, int type, int variant, float progress) {
      setData(zombie, type, variant, progress, 0.0F);
   }

   private static void setData(Zombie zombie, int type, int variant, float progress, float aux) {
      int packed = type
         | (variant & 15) << 4
         | Math.round(Mth.clamp(progress, 0.0F, 1.0F) * 255.0F) << 8
         | Math.round(Mth.clamp(aux, 0.0F, 1.0F) * 255.0F) << 16;
      if ((Integer)ZombiePursuitData.synced(zombie).get(DATA) != packed) {
         ZombiePursuitData.synced(zombie).set(DATA, packed);
      }
   }

   @SubscribeEvent
   public static void onJoin(EntityJoinLevelEvent event) {
      if (event.getEntity() instanceof Zombie zombie) {
         ensure(zombie);
         if (!event.getLevel().isClientSide()) {
            boolean present = zombie.goalSelector.getAvailableGoals().stream().anyMatch(w -> w.getGoal() instanceof ZombieSickness.FreezeGoal);
            if (!present) {
               zombie.goalSelector.addGoal(0, new ZombieSickness.FreezeGoal(zombie));
            }
         }
      }
   }

   @SubscribeEvent
   public static void onTick(EntityTickEvent.Post event) {
      if (event.getEntity() instanceof Zombie zombie) {
         ensure(zombie);
         if (zombie.level().isClientSide()) {
            clientTick(zombie);
         } else {
            serverTick(zombie);
         }

         refreshHitbox(zombie);
      }
   }

   private static void refreshHitbox(Zombie zombie) {
      if (zombie.isAddedToLevel() && !zombie.isRemoved()) {
         EntityDimensions expected = zombie.getDimensions(zombie.getPose());
         if (Math.abs(zombie.getBbHeight() - expected.height()) > 0.01F || Math.abs(zombie.getBbWidth() - expected.width()) > 0.01F) {
            zombie.refreshDimensions();
         }
      }
   }

   private static void clientTick(Zombie zombie) {
      if (type(zombie) == 5 && zombie.isAlive()) {
         float p = progress(zombie);
         float spew = spewAmount(p);
         if (!(spew < 0.05F)) {
            float scale = zombie.isBaby() ? 0.5F : 1.0F;
            float theta = 1.1F;
            float forward = (0.75F * Mth.sin(0.82F) + (2.0F * Mth.sin(theta) + 4.0F * Mth.cos(theta)) / 16.0F) * scale;
            float down = (-2.0F * Mth.cos(theta) + 4.0F * Mth.sin(theta)) / 16.0F;
            float height = (0.75F + 0.75F * Mth.cos(0.82F) - down) * scale;
            float yaw = zombie.yBodyRot * (float) (Math.PI / 180.0);
            double fx = (double)(-Mth.sin(yaw));
            double fz = (double)Mth.cos(yaw);
            double sx = fz;
            double sz = -fx;
            RandomSource r = zombie.getRandom();
            float burst = 1.0F - Mth.clamp((p - 0.47F) / 0.33F, 0.0F, 1.0F);
            int count = 2 + r.nextInt(2);

            for (int i = 0; i < count; i++) {
               double speed = (0.07 + 0.07 * (double)burst + r.nextDouble() * 0.06) * (double)scale;
               double side = (r.nextDouble() - 0.5) * 0.05;
               double x = zombie.getX() + fx * (double)forward + sx * side;
               double y = zombie.getY() + (double)height;
               double z = zombie.getZ() + fz * (double)forward + sz * side;
               double vx = fx * speed + sx * (r.nextDouble() - 0.5) * 0.03;
               double vy = -0.02 + r.nextDouble() * 0.05;
               double vz = fz * speed + sz * (r.nextDouble() - 0.5) * 0.03;
               zombie.level().addParticle((ParticleOptions)ZombiePursuitParticles.VOMIT.get(), x, y, z, vx, vy, vz);
            }
         }
      }
   }

   private static int intervalTicks() {
      return (Integer)ZombiePursuitConfig.SICK_EPISODE_INTERVAL_SECONDS.get() * 20;
   }

   private static boolean canBeSick(Zombie z, boolean grounded) {
      return z.isAlive()
         && !z.isNoAi()
         && z.getTarget() == null
         && grounded
         && !z.isInWaterOrBubble()
         && !z.isPassenger()
         && !z.isVehicle()
         && !z.isOnFire()
         && !z.isUsingItem()
         && !ZombiePursuitEvents.isChasing(z)
         && !ZombieClimbing.isClimbing(z)
         && !ZombieLedgeGrab.isBusy(z)
         && !ZombieParkour.isJumping(z)
         && ClimbAnim.state(z) == 0
         && HuskCrawl.amount(z, 0.0F) < 0.001F
         && !FallenSurvivorZombie.isFleeing(z)
         && !ClownZombie.isAttracted(z)
         && !DiscHorde.isLured(z);
   }

   private static boolean canStandUp(Zombie z) {
      return StructureProbe.canOccupy(z, EntityDimensions.scalable(0.6F, 1.95F).makeBoundingBox(z.position()));
   }

   private static void serverTick(Zombie z) {
      ZombieSickness.State s = STATES.computeIfAbsent(z, k -> {
         ZombieSickness.State n = new ZombieSickness.State();
         n.cooldown = 60 + z.getRandom().nextInt(Math.max(20, intervalTicks()));
         return n;
      });
      if (z.isAlive()) {
         boolean enabled = (Boolean)ZombiePursuitConfig.ENABLE_MOD.get() && (Boolean)ZombiePursuitConfig.ENABLE_SICK_ZOMBIES.get();
         if (!enabled) {
            if (s.type != 0) {
               stop(z, s, 100);
            }
         } else {
            if (z.onGround()) {
               s.airTicks = 0;
            } else {
               s.airTicks++;
            }

            boolean grounded = z.onGround() || s.type != 0 && s.airTicks < 8;
            boolean disturbed = z.hurtTime > 0 || !canBeSick(z, grounded);
            if (s.type == 0) {
               if (disturbed) {
                  s.cooldown = Math.max(s.cooldown, 80);
               } else {
                  if (--s.cooldown <= 0) {
                     begin(z, s, 0, false);
                  }
               }
            } else {
               if (!disturbed) {
                  tickEpisode(z, s);
               } else {
                  boolean down = s.type == 4 || s.type == 6;
                  int downTicks = s.type == 4 ? 90 : 24;
                  if (down && canKeepRising(z) && (s.rising || (s.type == 4 ? (float)s.t >= (float)downTicks * 0.92F : s.downP > 0.25F))) {
                     if (!s.rising) {
                        startRise(z, s);
                     }

                     s.speed = 1.6F;
                     tickEpisode(z, s);
                     return;
                  }

                  stop(z, s, 100 + z.getRandom().nextInt(100));
               }
            }
         }
      }
   }

   private static boolean canKeepRising(Zombie z) {
      return z.isAlive() && !z.isNoAi() && !z.isInWaterOrBubble() && !z.isOnFire() && !z.isPassenger();
   }

   private static void startRise(Zombie z, ZombieSickness.State s) {
      s.rising = true;
      s.riseFrom = s.type == 6 ? Mth.clamp(s.downP, 0.05F, 1.0F) : 1.0F;
      s.rt = 0.0F;
      s.lastG = 0.0F;
      s.heldTicks = 0;
      s.speed = 1.0F;
      s.yaw0 = z.getYRot();
      playGroan(z, 0.55F + z.getRandom().nextFloat() * 0.1F);
   }

   private static void stop(Zombie z, ZombieSickness.State s, int cooldown) {
      s.rising = false;
      s.rt = 0.0F;
      s.speed = 1.0F;
      s.type = 0;
      s.chain = false;
      s.cooldown = cooldown;
      setData(z, 0, 0, 0.0F);
   }

   private static void begin(Zombie z, ZombieSickness.State s, int forcedType, boolean continued) {
      RandomSource r = z.getRandom();
      boolean vomitOk = (Boolean)ZombiePursuitConfig.ENABLE_SICK_VOMIT.get();
      int type = forcedType;
      Direction wall = null;
      if (forcedType == 0) {
         Direction found = ZombiePursuitConfig.ENABLE_SICK_WALL_LEAN.get() && !z.isBaby() ? findWall(z) : null;
         int wStomach = 16;
         int wHead = 14;
         int wWall = found != null ? 18 : 0;
         int wLie = ZombiePursuitConfig.ENABLE_SICK_LIE_DOWN.get() && canStandUp(z) ? 30 : 0;
         int wVomit = vomitOk ? 22 : 0;
         int wSit = ZombiePursuitConfig.ENABLE_SICK_SIT.get() && canStandUp(z) ? 28 : 0;
         int roll = r.nextInt(wStomach + wHead + wWall + wLie + wVomit + wSit);
         if ((roll = roll - wStomach) < 0) {
            type = 1;
         } else if ((roll = roll - wHead) < 0) {
            type = 2;
         } else if ((roll = roll - wWall) < 0) {
            type = 3;
            wall = found;
         } else if ((roll = roll - wLie) < 0) {
            type = 4;
         } else if ((roll = roll - wSit) < 0) {
            type = 6;
         } else {
            type = 5;
         }
      }

      int variant = r.nextInt(2) == 0 ? 0 : 1;
      boolean chain = vomitOk && type != 5 && type != 4 && type != 6 && r.nextFloat() < 0.06F;
      if (chain) {
         variant |= 2;
      }

      if (continued) {
         variant |= 4;
      }

      s.type = type;
      s.variant = variant;
      s.t = 0;
      s.chain = chain;
      s.wall = wall;
      s.nudgeTicks = 0;
      s.heldTicks = 0;
      s.rising = false;
      s.rt = 0.0F;
      s.speed = 1.0F;
      s.lastG = 0.0F;

      s.dur = switch (type) {
         case 1 -> 80 + r.nextInt(70);
         case 2 -> 70 + r.nextInt(60);
         case 3 -> 110 + r.nextInt(80);
         case 4 -> 290 + r.nextInt(260);
         default -> 100 + r.nextInt(30);
         case 6 -> 184 + r.nextInt(300);
      };
      if (type == 1 || type == 2 || type == 3) {
         playGroan(z, 0.8F + r.nextFloat() * 0.2F);
      }

      setData(z, type, variant, 0.0F);
   }

   private static boolean crossed(float prev, float now, float mark) {
      return prev < mark && now >= mark;
   }

   private static void tickDown(Zombie z, ZombieSickness.State s) {
      RandomSource r = z.getRandom();
      ClimbShared.freeze(z);
      boolean lie = s.type == 4;
      int downTicks = lie ? 90 : 24;
      float riseTicks = lie ? 200.0F : 95.0F;
      if (!s.rising) {
         s.t++;
         if (lie && s.t == 37) {
            playSound(z, SoundEvents.PLAYER_SMALL_FALL, 0.35F, 0.7F);
         }

         if (lie && s.t == 77) {
            playSound(z, SoundEvents.PLAYER_BIG_FALL, 0.55F, 0.75F);
         }

         if (!lie && s.t == downTicks) {
            playSound(z, SoundEvents.PLAYER_SMALL_FALL, 0.35F, 0.7F);
         }

         if (s.t > downTicks && s.t % (lie ? 55 : 70) == 20) {
            playGroan(z, 0.6F + r.nextFloat() * 0.15F);
         }

         if (s.t >= s.dur) {
            startRise(z, s);
         }
      }

      float g = 0.0F;
      float p;
      if (!s.rising) {
         float u = Mth.clamp((float)s.t / (float)downTicks, 0.0F, 1.0F);
         p = lie ? u : smooth(u);
         s.downP = p;
      } else {
         float gNow = s.rt / riseTicks;
         if (gNow >= 0.5F && !canStandUp(z) && s.heldTicks < 200) {
            s.heldTicks++;
         } else {
            s.rt = s.rt + s.speed;
         }

         g = Mth.clamp(s.rt / riseTicks, 0.0F, 1.0F);
         p = s.riseFrom * (1.0F - smooth((g - 0.93F) / 0.07F));
         if (crossed(s.lastG, g, lie ? 0.22F : 0.14F)) {
            playSound(z, SoundEvents.PLAYER_SMALL_FALL, 0.3F, 0.8F);
         }

         for (float mark : lie ? new float[]{0.3F, 0.55F, 0.78F} : new float[]{0.25F, 0.5F, 0.72F}) {
            if (crossed(s.lastG, g, mark)) {
               playGroan(z, 0.5F + r.nextFloat() * 0.12F);
            }
         }

         s.lastG = g;
         if (lie && g > 0.87F) {
            float y = s.yaw0 + yawRamp(g);
            z.setYRot(y);
            z.setYBodyRot(y);
            z.setYHeadRot(y);
         }
      }

      setData(z, s.type, s.variant, p, g);
      if (s.rising && g >= 1.0F) {
         finish(z, s);
      }
   }

   private static void tickEpisode(Zombie z, ZombieSickness.State s) {
      if (s.type != 4 && s.type != 6) {
         RandomSource r = z.getRandom();
         ClimbShared.freeze(z);
         s.t++;
         float progress = Mth.clamp((float)s.t / (float)s.dur, 0.0F, 1.0F);
         switch (s.type) {
            case 1:
               if (s.t % 45 == 8) {
                  playGroan(z, 0.7F + r.nextFloat() * 0.15F);
               }
               break;
            case 2:
               if (s.t % 50 == 30) {
                  playGroan(z, 0.85F + r.nextFloat() * 0.2F);
               }
               break;
            case 3:
               tickWall(z, s);
               if (s.t % 60 == 40) {
                  playGroan(z, 0.75F + r.nextFloat() * 0.15F);
               }
            case 4:
            default:
               break;
            case 5:
               tickVomitSounds(z, s, progress);
         }

         setData(z, s.type, s.variant, progress);
         if (s.t >= s.dur) {
            finish(z, s);
         }
      } else {
         tickDown(z, s);
      }
   }

   private static void tickWall(Zombie z, ZombieSickness.State s) {
      if (s.wall != null) {
         ClimbShared.faceYaw(z, s.wall.toYRot(), 14.0F);
         BlockPos bp = BlockPos.containing(z.getX(), z.getY() + 0.05, z.getZ());
         double dist = wallDistance(z, bp, s.wall);
         double diff = 0.88 - dist;
         if (Math.abs(diff) > 0.03 && s.nudgeTicks < 30) {
            s.nudgeTicks++;
            double step = Math.signum(diff) * Math.min(0.05, Math.abs(diff) * 0.5);
            double vx = (double)(-s.wall.getStepX()) * step;
            double vz = (double)(-s.wall.getStepZ()) * step;
            z.setDeltaMovement(vx, z.getDeltaMovement().y, vz);
         }
      }
   }

   private static void tickVomitSounds(Zombie z, ZombieSickness.State s, float p) {
      RandomSource r = z.getRandom();

      for (float c : RETCH_AT) {
         if (s.t == Math.round(c * (float)s.dur)) {
            playSound(z, (SoundEvent)ZombiePursuitSounds.ZOMBIE_HURT.get(), 0.45F, 0.45F + r.nextFloat() * 0.15F);
         }
      }

      if (spewAmount(p) > 0.5F) {
         if (s.t == Math.round(0.47F * (float)s.dur) + 1) {
            playSound(z, (SoundEvent)ZombiePursuitSounds.ZOMBIE_HURT.get(), 0.5F, 0.4F);
         }

         if (s.t % 4 == 0) {
            playSound(z, SoundEvents.SLIME_SQUISH_SMALL, 0.55F, 0.5F + r.nextFloat() * 0.3F);
         }
      }

      if (s.t == s.dur - 10) {
         playGroan(z, 0.7F);
      }
   }

   private static void finish(Zombie z, ZombieSickness.State s) {
      if (s.chain && (Boolean)ZombiePursuitConfig.ENABLE_SICK_VOMIT.get()) {
         begin(z, s, 5, true);
      } else {
         if (s.type == 5 && z.getRandom().nextFloat() < 0.3F) {
            boolean lieOk = (Boolean)ZombiePursuitConfig.ENABLE_SICK_LIE_DOWN.get() && canStandUp(z);
            boolean sitOk = (Boolean)ZombiePursuitConfig.ENABLE_SICK_SIT.get() && canStandUp(z);
            if (lieOk || sitOk) {
               boolean lie = lieOk && (!sitOk || z.getRandom().nextFloat() < 0.4F);
               begin(z, s, lie ? 4 : 6, true);
               return;
            }
         }

         int avg = intervalTicks();
         stop(z, s, avg / 2 + z.getRandom().nextInt(Math.max(1, avg)));
      }
   }

   private static Direction findWall(Zombie z) {
      Level level = z.level();
      BlockPos bp = BlockPos.containing(z.getX(), z.getY() + 0.05, z.getZ());
      Direction best = null;
      double bestDist = Double.MAX_VALUE;

      for (Direction d : Plane.HORIZONTAL) {
         BlockPos low = bp.relative(d);
         BlockPos high = low.above();
         BlockState a = level.getBlockState(low);
         BlockState b = level.getBlockState(high);
         if (a.isFaceSturdy(level, low, d.getOpposite()) && b.isFaceSturdy(level, high, d.getOpposite())) {
            double dist = wallDistance(z, bp, d);
            if (dist < bestDist) {
               bestDist = dist;
               best = d;
            }
         }
      }

      return best;
   }

   private static double wallDistance(Zombie z, BlockPos bp, Direction d) {
      return switch (d) {
         case NORTH -> z.getZ() - (double)bp.getZ();
         case SOUTH -> (double)(bp.getZ() + 1) - z.getZ();
         case WEST -> z.getX() - (double)bp.getX();
         default -> (double)(bp.getX() + 1) - z.getX();
      };
   }

   private static void playGroan(Zombie z, float pitch) {
      playSound(z, (SoundEvent)ZombiePursuitSounds.ZOMBIE_AMBIENT.get(), 0.8F, pitch);
   }

   private static void playSound(Zombie z, SoundEvent sound, float volume, float pitch) {
      float natural = 0.97F + z.getRandom().nextFloat() * 0.06F;
      z.level().playSound(null, z.getX(), z.getY(), z.getZ(), sound, SoundSource.HOSTILE, volume, natural);
   }

   private static final class FreezeGoal extends Goal {
      private final Zombie zombie;

      FreezeGoal(Zombie zombie) {
         this.zombie = zombie;
         this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
      }

      public boolean canUse() {
         return ZombieSickness.isFrozen(this.zombie);
      }

      public boolean canContinueToUse() {
         return ZombieSickness.isFrozen(this.zombie);
      }

      public void tick() {
         this.zombie.getNavigation().stop();
      }
   }

   private static final class State {
      int cooldown;
      int type;
      int variant;
      int t;
      int dur;
      int heldTicks;
      boolean chain;
      Direction wall;
      int nudgeTicks;
      boolean rising;
      float rt;
      float speed = 1.0F;
      float yaw0;
      float lastG;
      int airTicks;
      float downP;
      float riseFrom = 1.0F;
   }
}
