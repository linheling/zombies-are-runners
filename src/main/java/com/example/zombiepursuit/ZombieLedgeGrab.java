package com.example.zombiepursuit;

import net.minecraft.tags.EntityTypeTags;
import com.example.zombiepursuit.compat.CrawlModCompat;
import com.example.zombiepursuit.compat.EnhancedAiCompat;
import com.example.zombiepursuit.compat.ModCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "zombies_are_runners",
   bus = EventBusSubscriber.Bus.GAME
)
public final class ZombieLedgeGrab {
   private static final int PHASE_NONE = 0;
   private static final int PHASE_WINDUP = 1;
   private static final int PHASE_LEAP = 2;
   private static final int PHASE_HANG = 3;
   private static final int PHASE_PULL = 4;
   private static final double MIN_RISE = 1.9;
   private static final double MAX_HANG_DISTANCE = 3.4;
   private static final int MAX_FORWARD_CELLS = 3;
   private static final int[] LATERAL_OFFSETS = new int[]{0, 1, -1};
   private static final int PULL_TIMEOUT = 120;
   private static final long FAIL_COOLDOWN = 80L;
   private static final long SUCCESS_COOLDOWN = 20L;
   private static final String PHASE = "zombie_pursuit.lg_phase";
   private static final String TICKS = "zombie_pursuit.lg_ticks";
   private static final String DURATION = "zombie_pursuit.lg_duration";
   private static final String DIR_X = "zombie_pursuit.lg_dir_x";
   private static final String DIR_Z = "zombie_pursuit.lg_dir_z";
   private static final String LEDGE_POS = "zombie_pursuit.lg_ledge_pos";
   private static final String TOP_Y = "zombie_pursuit.lg_top_y";
   private static final String START_X = "zombie_pursuit.lg_start_x";
   private static final String START_Y = "zombie_pursuit.lg_start_y";
   private static final String START_Z = "zombie_pursuit.lg_start_z";
   private static final String HANG_X = "zombie_pursuit.lg_hang_x";
   private static final String HANG_Y = "zombie_pursuit.lg_hang_y";
   private static final String HANG_Z = "zombie_pursuit.lg_hang_z";
   private static final String LAND_X = "zombie_pursuit.lg_land_x";
   private static final String LAND_Z = "zombie_pursuit.lg_land_z";
   private static final String HURT_ROLLED = "zombie_pursuit.lg_hurt_rolled";
   private static final String COOLDOWN_UNTIL = "zombie_pursuit.lg_cooldown_until";

   private ZombieLedgeGrab() {
   }

   @SubscribeEvent
   public static void onMobTick(EntityTickEvent.Post event) {
      if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide() || !mob.isAlive() || !mob.getType().is(EntityTypeTags.UNDEAD)) {
         return;
      }

      if (isBusy(mob) || !ZombieSickness.isFrozen(mob)) {
         if (!(Boolean)ZombiePursuitConfig.ENABLE_LEDGE_GRAB.get()) {
            if (isBusy(mob)) {
               abort(mob, 0L);
            }
         } else if (ModCompat.CRAWLMOD_LOADED && CrawlModCompat.isCrawling(mob)) {
            if (isBusy(mob)) {
               abort(mob, 0L);
            }
         } else if (isBusy(mob)) {
            tickPhase(mob);
         } else if (!ZombieParkour.isJumping(mob)) {
            if (mob instanceof Zombie zombie && ZombieClimbing.isClimbing(zombie)) {
               return;
            }

            tryStart(mob);
         }
      }
   }

   @SubscribeEvent
   public static void onLivingAttack(LivingIncomingDamageEvent event) {
      if (event.getSource().getEntity() instanceof Mob mob && !mob.level().isClientSide() && isBusy(mob)) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent
   public static void onJoin(EntityJoinLevelEvent event) {
      if (event.getEntity() instanceof Mob mob && !mob.level().isClientSide() && isBusy(mob)) {
         ZombiePursuitData.of(mob).putInt("zombie_pursuit.lg_phase", 0);
         mob.setNoGravity(false);
      }
   }

   public static boolean isBusy(Mob mob) {
      return ZombiePursuitData.of(mob).getInt("zombie_pursuit.lg_phase") > 0;
   }

   private static void tryStart(Mob mob) {
      if (((mob.tickCount + mob.getId()) & 1) == 0 && mob.onGround() && !mob.isInWaterOrBubble() && !mob.isPassenger() && !mob.isOnFire()) {
         CompoundTag data = ZombiePursuitData.of(mob);
         if (mob.level().getGameTime() >= data.getLong("zombie_pursuit.lg_cooldown_until")) {
            LivingEntity target = mob.getTarget();
            if (target != null && target.isAlive()) {
               if (mob instanceof Zombie zombie && !ZombiePursuitEvents.isChasing(zombie)) {
                  return;
               }

               double dx = target.getX() - mob.getX();
               double dz = target.getZ() - mob.getZ();
               if (!(dx * dx + dz * dz < 0.25)) {
                  if (!ClimbShared.climbableAhead(mob, dx, dz)) {
                     Path path = mob.getNavigation().getPath();
                     if (path == null || path.isDone() || !path.canReach()) {
                        ZombieLedgeGrab.Ledge ledge = findLedge(mob, dx, dz);
                        if (ledge != null && !(target.getY() < ledge.topY() - 0.35)) {
                           begin(mob, ledge);
                        } else {
                           // Nothing grabbable: without a back-off the whole scan ran again two ticks later,
                           // forever, for every zombie that cannot reach its target. That is the common case
                           // when the player stands on something too high.
                           setCooldown(mob, FAIL_COOLDOWN + mob.getRandom().nextInt(40));
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static ZombieLedgeGrab.Ledge findLedge(Mob mob, double dx, double dz) {
      int sx = dx >= 0.0 ? 1 : -1;
      int sz = dz >= 0.0 ? 1 : -1;
      boolean xMajor = Math.abs(dx) >= Math.abs(dz);
      double minor = xMajor ? Math.abs(dz) : Math.abs(dx);
      ZombieLedgeGrab.Ledge best = null;
      double bestScore = Double.MAX_VALUE;
      int[][] directions = xMajor ? new int[][]{{sx, 0}, {0, sz}} : new int[][]{{0, sz}, {sx, 0}};

      for (int i = 0; i < directions.length && (i != 1 || !(minor < 1.5)); i++) {
         ZombieLedgeGrab.Ledge ledge = findInDirection(mob, directions[i][0], directions[i][1]);
         if (ledge != null) {
            double score = scoreOf(mob, ledge) + (double)i * 1.5;
            if (score < bestScore) {
               bestScore = score;
               best = ledge;
            }
         }
      }

      return best;
   }

   private static double scoreOf(Mob mob, ZombieLedgeGrab.Ledge ledge) {
      double hx = ledge.hangX() - mob.getX();
      double hz = ledge.hangZ() - mob.getZ();
      return Math.sqrt(hx * hx + hz * hz) + Math.abs(ledge.topY() - mob.getY()) * 0.2;
   }

   private static ZombieLedgeGrab.Ledge findInDirection(Mob mob, int cx, int cz) {
      Level level = mob.level();
      double reach = (double)mob.getBbHeight() * 1.1;
      double half = (double)mob.getBbWidth() * 0.5;
      double maxRise = reach + 0.95;
      int originX = Mth.floor(mob.getX());
      int originZ = Mth.floor(mob.getZ());
      int baseY = Mth.floor(mob.getY() + 0.01);
      int perpX = -cz;
      int perpZ = cx;
      ZombieLedgeGrab.Ledge best = null;
      double bestScore = Double.MAX_VALUE;

      for (int k = 1; k <= 3; k++) {
         for (int lat : LATERAL_OFFSETS) {
            int lx = originX + cx * k + perpX * lat;
            int lz = originZ + cz * k + perpZ * lat;

            for (int by = baseY + 1; by <= baseY + 3; by++) {
               double topY = (double)by + 1.0;
               double rise = topY - mob.getY();
               if (!(rise < 1.9) && !(rise > maxRise)) {
                  BlockPos ledgePos = new BlockPos(lx, by, lz);
                  BlockState ledgeState = StructureProbe.stateAt(level, ledgePos);
                  if (!ClimbShared.isClimbable(ledgeState)
                     && StructureProbe.solidAt(level, ledgePos)
                     && !(StructureProbe.surfaceY(level, ledgePos) - ledgePos.getY() < 0.99)
                     && !StructureProbe.hasFluidAt(level, ledgePos)
                     && ClimbShared.isFree(level, ledgePos.above())
                     && ClimbShared.isFree(level, ledgePos.above(2))) {
                     double landX = (double)lx + 0.5;
                     double landZ = (double)lz + 0.5;
                     double hangX = landX - (double)cx * (0.5 + half + 0.015);
                     double hangZ = landZ - (double)cz * (0.5 + half + 0.015);
                     double hangY = Math.max(topY - reach, mob.getY());
                     double ddx = hangX - mob.getX();
                     double ddz = hangZ - mob.getZ();
                     double dist = Math.sqrt(ddx * ddx + ddz * ddz);
                     if (!(dist > 3.4) && ClimbShared.canOccupyAt(mob, hangX, hangY, hangZ) && ClimbShared.canOccupyAt(mob, landX, topY, landZ)) {
                        int duration = leapDuration(dist, hangY - mob.getY());
                        if (leapPathClear(mob, mob.getX(), mob.getY(), mob.getZ(), hangX, hangY, hangZ, duration)) {
                           double score = dist + (double)Math.abs(lat) * 0.6 + rise * 0.2;
                           if (score < bestScore) {
                              bestScore = score;
                              best = new ZombieLedgeGrab.Ledge(cx, cz, ledgePos, topY, hangX, hangY, hangZ, landX, landZ);
                           }
                        }
                     }
                  }
               }
            }
         }
      }

      return best;
   }

   private static int leapDuration(double dist, double dy) {
      return Mth.clamp((int)Math.round(2.0 + dist * 0.7 + Math.max(0.0, dy) * 1.0), 3, 7);
   }

   private static Vec3 leapPoint(double sx, double sy, double sz, double hx, double hy, double hz, double t) {
      t = Mth.clamp(t, 0.0, 1.0);
      double dy = hy - sy;
      double rise = 1.0 - (1.0 - t) * (1.0 - t) * (1.0 - t);
      double bump = (0.25 + 0.15 * Math.max(0.0, dy)) * 4.0 * t * (1.0 - t);
      return new Vec3(sx + (hx - sx) * (1.0 - (1.0 - t) * (1.0 - t)), sy + dy * rise + bump, sz + (hz - sz) * (1.0 - (1.0 - t) * (1.0 - t)));
   }

   private static boolean leapPathClear(Mob mob, double sx, double sy, double sz, double hx, double hy, double hz, int duration) {
      for (int i = 1; i <= 5; i++) {
         Vec3 p = leapPoint(sx, sy, sz, hx, hy, hz, (double)i / 5.0);
         if (!ClimbShared.canOccupyAt(mob, p.x, p.y, p.z)) {
            return false;
         }
      }

      return true;
   }

   private static void begin(Mob mob, ZombieLedgeGrab.Ledge ledge) {
      EnhancedAiCompat.stopBlockBreaking(mob);
      if (ModCompat.CRAWLMOD_LOADED) {
         CrawlModCompat.stopCrawling(mob);
      }

      CompoundTag data = ZombiePursuitData.of(mob);
      data.putInt("zombie_pursuit.lg_phase", 1);
      data.putInt("zombie_pursuit.lg_ticks", 0);
      data.putInt("zombie_pursuit.lg_duration", 1 + (int)(ClimbShared.personality(mob) * 1.5));
      data.putInt("zombie_pursuit.lg_dir_x", ledge.cx());
      data.putInt("zombie_pursuit.lg_dir_z", ledge.cz());
      data.putLong("zombie_pursuit.lg_ledge_pos", ledge.block().asLong());
      data.putDouble("zombie_pursuit.lg_top_y", ledge.topY());
      data.putDouble("zombie_pursuit.lg_hang_x", ledge.hangX());
      data.putDouble("zombie_pursuit.lg_hang_y", ledge.hangY());
      data.putDouble("zombie_pursuit.lg_hang_z", ledge.hangZ());
      data.putDouble("zombie_pursuit.lg_land_x", ledge.landX());
      data.putDouble("zombie_pursuit.lg_land_z", ledge.landZ());
      data.putBoolean("zombie_pursuit.lg_hurt_rolled", false);
      ClimbShared.freeze(mob);
      mob.setDeltaMovement(0.0, mob.getDeltaMovement().y, 0.0);
      ClimbAnim.set(mob, 6, 0.0F);
   }

   private static void tickPhase(Mob mob) {
      CompoundTag data = ZombiePursuitData.of(mob);
      int cx = data.getInt("zombie_pursuit.lg_dir_x");
      int cz = data.getInt("zombie_pursuit.lg_dir_z");
      if (!mob.isOnFire() && !mob.isInWaterOrBubble() && !mob.isPassenger() && isLedgeStillValid(mob, BlockPos.of(data.getLong("zombie_pursuit.lg_ledge_pos")))) {
         ZombieActionLock.lock(mob, 4);
         ClimbShared.hold(mob);
         EnhancedAiCompat.stopBlockBreaking(mob);
         mob.swinging = false;
         mob.swingTime = 0;
         ClimbShared.faceYaw(mob, ClimbShared.yawOf((double)cx, (double)cz), 35.0F);
         switch (data.getInt("zombie_pursuit.lg_phase")) {
            case 1:
               tickWindup(mob, data);
               break;
            case 2:
               tickLeap(mob, data);
               break;
            case 3:
               tickHang(mob, data);
               break;
            case 4:
               tickPull(mob, data, cx, cz);
               break;
            default:
               abort(mob, 0L);
         }
      } else {
         abort(mob, 80L);
      }
   }

   private static void tickWindup(Mob mob, CompoundTag data) {
      LivingEntity target = mob.getTarget();
      if (target != null && target.isAlive()) {
         int ticks = data.getInt("zombie_pursuit.lg_ticks") + 1;
         int duration = data.getInt("zombie_pursuit.lg_duration");
         mob.setDeltaMovement(0.0, mob.getDeltaMovement().y, 0.0);
         ClimbAnim.set(mob, 6, (float)ticks / (float)duration);
         if (ticks < duration) {
            data.putInt("zombie_pursuit.lg_ticks", ticks);
         } else {
            double hx = data.getDouble("zombie_pursuit.lg_hang_x");
            double hy = data.getDouble("zombie_pursuit.lg_hang_y");
            double hz = data.getDouble("zombie_pursuit.lg_hang_z");
            double dist = Math.sqrt(Math.pow(hx - mob.getX(), 2.0) + Math.pow(hz - mob.getZ(), 2.0));
            data.putInt("zombie_pursuit.lg_phase", 2);
            data.putInt("zombie_pursuit.lg_ticks", 0);
            data.putInt("zombie_pursuit.lg_duration", leapDuration(dist, hy - mob.getY()));
            data.putDouble("zombie_pursuit.lg_start_x", mob.getX());
            data.putDouble("zombie_pursuit.lg_start_y", mob.getY());
            data.putDouble("zombie_pursuit.lg_start_z", mob.getZ());
            mob.setNoGravity(true);
            ClimbAnim.set(mob, 2, 0.0F);
         }
      } else {
         abort(mob, 80L);
      }
   }

   private static void tickLeap(Mob mob, CompoundTag data) {
      int ticks = data.getInt("zombie_pursuit.lg_ticks");
      int duration = data.getInt("zombie_pursuit.lg_duration");
      double sx = data.getDouble("zombie_pursuit.lg_start_x");
      double sy = data.getDouble("zombie_pursuit.lg_start_y");
      double sz = data.getDouble("zombie_pursuit.lg_start_z");
      double hx = data.getDouble("zombie_pursuit.lg_hang_x");
      double hy = data.getDouble("zombie_pursuit.lg_hang_y");
      double hz = data.getDouble("zombie_pursuit.lg_hang_z");
      Vec3 expected = leapPoint(sx, sy, sz, hx, hy, hz, (double)ticks / (double)duration);
      if (mob.position().distanceTo(expected) > 1.6 || rollHurt(mob, data)) {
         abort(mob, 80L);
      } else if (ticks >= duration) {
         if (mob.position().distanceTo(new Vec3(hx, hy, hz)) > 0.7) {
            abort(mob, 80L);
         } else {
            data.putInt("zombie_pursuit.lg_phase", 3);
            data.putInt("zombie_pursuit.lg_ticks", 0);
            data.putInt("zombie_pursuit.lg_duration", 9 + (int)(ClimbShared.personality(mob) * 10.0));
            mob.setDeltaMovement(0.0, 0.0, 0.0);
            ClimbAnim.set(mob, 3, 0.0F);
         }
      } else {
         Vec3 next = leapPoint(sx, sy, sz, hx, hy, hz, (double)(ticks + 1) / (double)duration);
         Vec3 delta = next.subtract(mob.position());
         mob.setDeltaMovement(delta);
         data.putInt("zombie_pursuit.lg_ticks", ticks + 1);
         ClimbAnim.set(mob, 2, (float)(ticks + 1) / (float)duration);
      }
   }

   private static void tickHang(Mob mob, CompoundTag data) {
      int ticks = data.getInt("zombie_pursuit.lg_ticks") + 1;
      int duration = data.getInt("zombie_pursuit.lg_duration");
      if (rollHurt(mob, data)) {
         abort(mob, 80L);
      } else {
         double hx = data.getDouble("zombie_pursuit.lg_hang_x");
         double hy = data.getDouble("zombie_pursuit.lg_hang_y") + 0.06 * Math.sin((double)ticks * 0.9);
         double hz = data.getDouble("zombie_pursuit.lg_hang_z");
         Vec3 pull = new Vec3(hx - mob.getX(), hy - mob.getY(), hz - mob.getZ()).scale(0.7);
         double len = pull.length();
         if (len > 0.6) {
            pull = pull.scale(0.6 / len);
         }

         mob.setDeltaMovement(pull);
         ClimbAnim.set(mob, 3, (float)ticks / (float)duration);
         if (ticks >= duration) {
            data.putInt("zombie_pursuit.lg_phase", 4);
            data.putInt("zombie_pursuit.lg_ticks", 0);
            ClimbAnim.set(mob, 4, 0.0F);
         } else {
            data.putInt("zombie_pursuit.lg_ticks", ticks);
         }
      }
   }

   private static void tickPull(Mob mob, CompoundTag data, int cx, int cz) {
      int ticks = data.getInt("zombie_pursuit.lg_ticks") + 1;
      data.putInt("zombie_pursuit.lg_ticks", ticks);
      if (ticks > 120) {
         abort(mob, 80L);
      } else {
         double topY = data.getDouble("zombie_pursuit.lg_top_y");
         double hangY = data.getDouble("zombie_pursuit.lg_hang_y");
         double landX = data.getDouble("zombie_pursuit.lg_land_x");
         double landZ = data.getDouble("zombie_pursuit.lg_land_z");
         double y = mob.getY();
         double remainingY = topY + 0.08 - y;
         double vy = remainingY > 0.01 ? Mth.clamp(remainingY * 0.18, 0.03, 0.13) : 0.0;
         double rx = landX - mob.getX();
         double rz = landZ - mob.getZ();
         double rem = Math.sqrt(rx * rx + rz * rz);
         double vx;
         double vz;
         if (y >= topY + 0.005 && rem > 0.001) {
            double speed = Mth.clamp(rem * 0.2, 0.03, 0.12);
            vx = rx / rem * speed;
            vz = rz / rem * speed;
         } else {
            vx = (double)cx * 0.02;
            vz = (double)cz * 0.02;
         }

         mob.setDeltaMovement(vx, vy, vz);
         double rise = Math.max(0.5, topY - hangY);
         float up = (float)Mth.clamp((y - hangY) / rise, 0.0, 1.0);
         float forward = y >= topY ? (float)Mth.clamp(1.0 - rem / 0.8, 0.0, 1.0) : 0.0F;
         ClimbAnim.set(mob, 4, up * 0.6F + forward * 0.4F);
         if (y >= topY && rem < 0.15) {
            finish(mob, cx, cz);
         }
      }
   }

   private static boolean rollHurt(Mob mob, CompoundTag data) {
      if (mob.hurtTime > 0 && !data.getBoolean("zombie_pursuit.lg_hurt_rolled")) {
         data.putBoolean("zombie_pursuit.lg_hurt_rolled", true);
         return mob.getRandom().nextFloat() < 0.55F;
      } else {
         return false;
      }
   }

   private static boolean isLedgeStillValid(Mob mob, BlockPos pos) {
      Level level = mob.level();
      return StructureProbe.solidAt(level, pos) && ClimbShared.isFree(level, pos.above()) && ClimbShared.isFree(level, pos.above(2));
   }

   private static void finish(Mob mob, int cx, int cz) {
      release(mob);
      mob.setDeltaMovement((double)cx * 0.04, 0.0, (double)cz * 0.04);
      mob.fallDistance = 0.0F;
      setCooldown(mob, 20L);
      ClimbAnim.startRecover(mob);
   }

   private static void abort(Mob mob, long cooldown) {
      release(mob);
      if (cooldown > 0L) {
         setCooldown(mob, cooldown);
      }
   }

   private static void release(Mob mob) {
      CompoundTag data = ZombiePursuitData.of(mob);
      data.putInt("zombie_pursuit.lg_phase", 0);
      data.remove("zombie_pursuit.lg_ticks");
      data.remove("zombie_pursuit.lg_duration");
      data.remove("zombie_pursuit.lg_dir_x");
      data.remove("zombie_pursuit.lg_dir_z");
      data.remove("zombie_pursuit.lg_ledge_pos");
      data.remove("zombie_pursuit.lg_top_y");
      data.remove("zombie_pursuit.lg_start_x");
      data.remove("zombie_pursuit.lg_start_y");
      data.remove("zombie_pursuit.lg_start_z");
      data.remove("zombie_pursuit.lg_hang_x");
      data.remove("zombie_pursuit.lg_hang_y");
      data.remove("zombie_pursuit.lg_hang_z");
      data.remove("zombie_pursuit.lg_land_x");
      data.remove("zombie_pursuit.lg_land_z");
      data.remove("zombie_pursuit.lg_hurt_rolled");
      mob.setNoGravity(false);
      ClimbAnim.set(mob, 0, 0.0F);
   }

   private static void setCooldown(Mob mob, long ticks) {
      ZombiePursuitData.of(mob).putLong("zombie_pursuit.lg_cooldown_until", mob.level().getGameTime() + ticks);
   }

   private static record Ledge(int cx, int cz, BlockPos block, double topY, double hangX, double hangY, double hangZ, double landX, double landZ) {
   }
}
