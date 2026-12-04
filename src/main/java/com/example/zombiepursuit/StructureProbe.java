package com.example.zombiepursuit;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.fml.ModList;

/**
 * Block / free-space queries that also see Sable physics-structure (sub-level) blocks.
 *
 * <p>Vanilla {@code level.getBlockState(pos)} and {@code level.noCollision(...)} are blind to sub-levels: their
 * blocks live in the same {@link Level} but at the sub-level's <em>local</em> coordinates, and vanilla collision
 * never learns about them. That is why climbing, ledge grabbing and parkour work on solid ground and silently do
 * nothing on a ship.</p>
 *
 * <p>This class is the single place that bridges the gap: {@link #stateAt} and friends prefer the sub-level's
 * block when one exists and fall back to the world block, and {@link #canOccupy} adds sub-level collision on top
 * of {@code level.noCollision}.</p>
 *
 * <p>Without Sable installed every method degrades to exactly the vanilla behaviour behind one boolean check, and
 * {@link SableStructureAccess} — the only class holding Sable types — is never linked.</p>
 */
public final class StructureProbe {
    private static boolean sablePresent;

    /** Per-thread, per-tick memo so a climb scan does not re-run the sub-level spatial query per block. */
    private static final ThreadLocal<Cache> CACHE = ThreadLocal.withInitial(Cache::new);

    private StructureProbe() {
    }

    /** Called once from the mod constructor. */
    public static void bootstrap() {
        sablePresent = ModList.get().isLoaded("sable");
    }

    public static boolean available() {
        return sablePresent;
    }

    public static boolean enabled() {
        return sablePresent && (Boolean) ZombiePursuitConfig.ENABLE_STRUCTURE_SUPPORT.get();
    }

    /**
     * Block at {@code pos}: the world block when it actually blocks motion, otherwise the sub-level's block.
     *
     * <p>"World first, but only when it is solid" matters for structures placed on the ground: the sub-level's
     * world bounding box also covers terrain positions, and preferring the sub-level unconditionally made the
     * probe report ship blocks at spots the zombie was standing on world terrain — paths, climb probes and
     * line-of-sight then disagreed with what the zombie could physically touch.</p>
     */
    public static BlockState stateAt(Level level, BlockPos pos) {
        if (!enabled()) {
            return level.getBlockState(pos);
        }
        SableStructureAccess.Sample sample = sample(level, pos);
        return sample != null ? sample.state() : level.getBlockState(pos);
    }

    /** Whether anything at {@code pos} has a collision shape (world or sub-level). */
    public static boolean solidAt(Level level, BlockPos pos) {
        if (!enabled()) {
            return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
        }
        SableStructureAccess.Sample sample = sample(level, pos);
        if (sample != null) {
            return !sample.state().getCollisionShape(level, sample.localPos()).isEmpty();
        }
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    /** {@code state.blocksMotion()} for the combined view of world + sub-level blocks. */
    public static boolean blocksMotionAt(Level level, BlockPos pos) {
        return stateAt(level, pos).blocksMotion();
    }

    public static boolean hasFluidAt(Level level, BlockPos pos) {
        return !stateAt(level, pos).getFluidState().isEmpty();
    }

    /**
     * World-space Y of the top of the collision shape at {@code pos}; the block's own floor when nothing collides
     * there. Equivalent to {@code pos.getY() + shape.max(Axis.Y)} but also correct for sub-level blocks.
     */
    public static double surfaceY(Level level, BlockPos pos) {
        if (!enabled()) {
            return pos.getY() + level.getBlockState(pos).getCollisionShape(level, pos)
                    .max(net.minecraft.core.Direction.Axis.Y);
        }
        SableStructureAccess.Sample sample = sample(level, pos);
        if (sample != null) {
            return sample.surfaceY();
        }
        return pos.getY() + level.getBlockState(pos).getCollisionShape(level, pos)
                .max(net.minecraft.core.Direction.Axis.Y);
    }

    /**
     * {@code level.noCollision(entity, box)} plus sub-level collision. Conservative for rotated structures
     * (see {@link SableStructureAccess#blocked}).
     */
    public static boolean canOccupy(Entity entity, AABB box) {
        if (!entity.level().noCollision(entity, box)) {
            return false;
        }
        return !enabled() || !SableStructureAccess.blocked(entity.level(), box);
    }

    private static SableStructureAccess.Sample sample(Level level, BlockPos pos) {
        // A world block that blocks motion always wins: the zombie physically cannot be inside it, so it must
        // be terrain / a real world block rather than the structure overlapping it.
        if (level.getBlockState(pos).blocksMotion()) {
            return null;
        }
        Cache cache = CACHE.get();
        long now = level.getGameTime();
        if (cache.level != level || cache.tick != now) {
            cache.level = level;
            cache.tick = now;
            cache.samples.clear();
        }
        return cache.samples.computeIfAbsent(pos.immutable(), p -> SableStructureAccess.sample(level, p));
    }

    private static final class Cache {
        Level level;
        long tick = Long.MIN_VALUE;
        final Map<BlockPos, SableStructureAccess.Sample> samples = new HashMap<>();
    }
}
