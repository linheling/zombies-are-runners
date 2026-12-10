package com.example.zombiepursuit;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Hearing: breaking, placing and sprinting make noise that pulls zombies in.
 *
 * <p>This is the one thing line of sight must not gate — the whole point is that a zombie behind a wall starts
 * walking towards the sound. Two tiers:</p>
 *
 * <ul>
 *   <li>close enough ({@code hearing.lockOnRadius}) → the zombie is given the player as its target directly,
 *       bypassing vanilla's line-of-sight targeting. From there the normal chase pipeline (alert pause → chase)
 *       takes over.</li>
 *   <li>further out → only the position is remembered, and the zombie walks over to investigate it for
 *       {@code hearing.investigateSeconds}. When it arrives, the memory is dropped and it goes back to calm.</li>
 * </ul>
 *
 * <p>Noise is server-side and throttled per player, so mining a block per tick does not spam the scan.</p>
 */
@EventBusSubscriber(modid = ZombiePursuitMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class ZombieHearing {
    private static final String NOISE_X = "zombie_pursuit.noise_x";
    private static final String NOISE_Y = "zombie_pursuit.noise_y";
    private static final String NOISE_Z = "zombie_pursuit.noise_z";
    private static final String NOISE_UNTIL = "zombie_pursuit.noise_until";

    /** Two block events from the same player closer together than this are folded into one. */
    private static final int MIN_GAP_TICKS = 4;
    private static final double ARRIVED_SQR = 2.25;

    private static final Map<UUID, Long> LAST_NOISE = new ConcurrentHashMap<>();

    /**
     * Zombie -> the player whose noise it is currently following.
     *
     * <p>Vanilla's target goals drop a target they cannot see (the zombie target goal is created with
     * {@code mustSee = true}), so a plain {@code setTarget} survives about a tick. Re-asserting from this cache
     * every tick is what makes "hear through a wall" actually stick; it is a transient hint, so it deliberately
     * is not persisted with the world.</p>
     */
    private static final Map<UUID, Heard> HEARD = new ConcurrentHashMap<>();

    private record Heard(Player player, long until) {
    }

    private ZombieHearing() {
    }

    // ------------------------------------------------------------------ cache lifetime

    /**
     * Both caches are keyed by UUID and only consulted from the zombie side, so without an owner-side hook a zombie
     * that dies, unloads or simply keeps a target forever leaves its entry — and the {@link Heard} record pins the
     * {@link Player} object with it. {@code LAST_NOISE} additionally holds a world game time, which is meaningless
     * after a reload into a different save in the same JVM.
     */
    @SubscribeEvent
    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (event.getEntity() instanceof Zombie zombie) {
            HEARD.remove(zombie.getUUID());
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID playerId = event.getEntity().getUUID();
        LAST_NOISE.remove(playerId);
        HEARD.entrySet().removeIf(entry -> entry.getValue().player().getUUID().equals(playerId));
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        LAST_NOISE.clear();
        HEARD.clear();
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        LAST_NOISE.clear();
        HEARD.clear();
    }

    // ------------------------------------------------------------------ noise sources

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Player player = event.getPlayer();
        if (!huntable(player)) {
            return;
        }
        emit(level, Vec3.atCenterOf(event.getPos()),
                (Double) ZombiePursuitConfig.HEARING_BREAK_RADIUS.get(), player);
    }

    @SubscribeEvent
    public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (!(event.getEntity() instanceof Player player) || !huntable(player)) {
            return;
        }
        emit(level, Vec3.atCenterOf(event.getPos()),
                (Double) ZombiePursuitConfig.HEARING_PLACE_RADIUS.get(), player);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!player.isSprinting() || !player.onGround() || player.isShiftKeyDown() || !huntable(player)) {
            return;
        }
        if (player.tickCount % (Integer) ZombiePursuitConfig.HEARING_RUN_INTERVAL_TICKS.get() != 0) {
            return;
        }
        emit(player.serverLevel(), player.position(),
                (Double) ZombiePursuitConfig.HEARING_RUN_RADIUS.get(), player);
    }

    // ------------------------------------------------------------------ core

    /** Emits a noise at {@code pos}; {@code source} may be {@code null} for an unattributed sound. */
    static void emit(ServerLevel level, Vec3 pos, double radius, Player source) {
        if (!(Boolean) ZombiePursuitConfig.ENABLE_MOD.get()
                || !(Boolean) ZombiePursuitConfig.ENABLE_HEARING.get()
                || !(Boolean) ZombiePursuitConfig.ENABLE_CHASING.get()) {
            return;
        }
        if (source != null && !huntable(source)) {
            source = null;
        }
        if (source != null) {
            long now = level.getGameTime();
            Long last = LAST_NOISE.get(source.getUUID());
            if (last != null && now - last < MIN_GAP_TICKS) {
                return;
            }
            LAST_NOISE.put(source.getUUID(), now);
        }

        AABB box = new AABB(pos, pos).inflate(radius);
        for (Zombie zombie : level.getEntitiesOfClass(Zombie.class, box)) {
            if (!zombie.isAlive() || zombie.isRemoved() || ZombieSickness.isFrozen(zombie)) {
                continue;
            }
            double distanceSqr = zombie.distanceToSqr(pos);
            if (distanceSqr > radius * radius) {
                continue;
            }
            alert(zombie, level, pos, distanceSqr, source);
        }
    }

    private static void alert(Zombie zombie, ServerLevel level, Vec3 pos, double distanceSqr, Player source) {
        CompoundTag state = ZombiePursuitData.of(zombie);
        state.putDouble(NOISE_X, pos.x);
        state.putDouble(NOISE_Y, pos.y);
        state.putDouble(NOISE_Z, pos.z);
        long until = level.getGameTime() + 20L * (Integer) ZombiePursuitConfig.HEARING_INVESTIGATE_SECONDS.get();
        state.putLong(NOISE_UNTIL, until);

        LivingEntity target = zombie.getTarget();
        boolean hasTarget = target != null && target.isAlive();
        double lockRadius = (Double) ZombiePursuitConfig.HEARING_LOCK_ON_RADIUS.get();
        if (source != null && distanceSqr <= lockRadius * lockRadius) {
            // Remember who made the noise even if it already had a target; the chase handler re-asserts it.
            HEARD.put(zombie.getUUID(), new Heard(source, until));
            if (!hasTarget) {
                // Deliberately no line-of-sight check: that is the whole feature.
                zombie.setTarget(source);
            }
        }
    }

    // ------------------------------------------------------------------ investigation

    /**
     * Called from the tick handler when a zombie has no valid target. Returns {@code true} while the zombie is
     * still following the noise (or the player that made it), so the caller leaves it alone instead of calming
     * it down.
     */
    public static boolean tickInvestigation(Zombie zombie) {
        long now = zombie.level().getGameTime();

        // 1) A player was close enough to lock on. Vanilla drops invisible targets within a tick, so re-assert.
        Heard heard = HEARD.get(zombie.getUUID());
        if (heard != null) {
            if (now > heard.until() || heard.player().isRemoved() || !stillHearable(zombie, heard.player())) {
                HEARD.remove(zombie.getUUID());
            } else {
                zombie.setTarget(heard.player());
                return true;
            }
        }

        // 2) Otherwise just walk over to where the sound came from.
        CompoundTag state = ZombiePursuitData.of(zombie);
        long until = state.getLong(NOISE_UNTIL);
        if (until <= 0L) {
            return false;
        }
        if (now > until) {
            forget(zombie, state);
            zombie.getNavigation().stop();
            return false;
        }

        double x = state.getDouble(NOISE_X);
        double y = state.getDouble(NOISE_Y);
        double z = state.getDouble(NOISE_Z);
        if (zombie.distanceToSqr(x, y, z) < ARRIVED_SQR) {
            forget(zombie, state);
            zombie.getNavigation().stop();
            return false;
        }

        ZombiePursuitEvents.setMovementSpeedPublic(zombie, (Double) ZombiePursuitConfig.CALM_SPEED.get());
        // Same split as the disc horde: wants-a-path is not may-search-now, and the noise position never moves, so
        // re-asking on a modulo is pure waste.
        if (zombie.getNavigation().isDone() && ZombiePathfinding.claimAttempt(zombie, 10)) {
            // Target the noise horizontally at the zombie's own height: pathing to the exact Y of a player
            // standing on a block (or one block above the floor) frequently finds no path at all.
            Path path = zombie.getNavigation().createPath(x, zombie.getY(), z, 1);
            ZombiePathfinding.noteResult(zombie, path, 40);
            if (path != null) {
                zombie.getNavigation().moveTo(path, 1.0);
            }
        }

        float yaw = (float) (Math.atan2(-(x - zombie.getX()), z - zombie.getZ()) * 180.0 / Math.PI);
        zombie.setYHeadRot(yaw);
        return true;
    }

    /** A heard player stays a valid target while it is alive, huntable, in the same level and not too far. */
    private static boolean stillHearable(Zombie zombie, Player player) {
        if (!huntable(player) || player.level() != zombie.level()) {
            return false;
        }
        double keepDistance = (Double) ZombiePursuitConfig.HEARING_BREAK_RADIUS.get() * 2.0;
        return zombie.distanceToSqr(player) <= keepDistance * keepDistance;
    }

    public static boolean isInvestigating(Zombie zombie) {
        long now = zombie.level().getGameTime();
        Heard heard = HEARD.get(zombie.getUUID());
        if (heard != null && now <= heard.until()) {
            return true;
        }
        long until = ZombiePursuitData.of(zombie).getLong(NOISE_UNTIL);
        return until > 0L && now <= until;
    }

    private static void forget(Zombie zombie, CompoundTag state) {
        HEARD.remove(zombie.getUUID());
        state.remove(NOISE_X);
        state.remove(NOISE_Y);
        state.remove(NOISE_Z);
        state.remove(NOISE_UNTIL);
    }

    private static boolean huntable(Player player) {
        return player.isAlive() && !player.isSpectator() && !player.isCreative();
    }
}
