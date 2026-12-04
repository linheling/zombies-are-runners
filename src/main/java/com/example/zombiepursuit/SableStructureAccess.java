package com.example.zombiepursuit;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.sublevel.SubLevel;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.joml.Vector3d;

/**
 * The only class that touches Sable types.
 *
 * <p>Loaded lazily: {@link StructureProbe} only reaches it after {@code ModList.isLoaded("sable")} succeeded, so
 * a server without Sable never links this class and never sees a {@code NoClassDefFoundError}.</p>
 *
 * <p>Sable keeps sub-level blocks in <em>the same {@link Level}</em>, addressed in the sub-level's local
 * coordinates. To read the block under a world position you invert the sub-level pose; that is the same thing
 * Sable's own {@code mixin/climbing_sub_levels/LivingEntityMixin} does for ladders.</p>
 */
final class SableStructureAccess {
    /**
     * @param state    the sub-level block
     * @param localPos where that block lives (needed to evaluate its collision shape)
     * @param surfaceY world-space Y of the top of its collision shape
     */
    record Sample(BlockState state, BlockPos localPos, double surfaceY) {
    }

    private SableStructureAccess() {
    }

    /** Sub-level block under a world position, {@code null} when the sub-level has nothing (air) there. */
    static Sample sample(Level level, BlockPos worldPos) {
        Vector3d local = new Vector3d();
        Vector3d probe = new Vector3d(worldPos.getX() + 0.5, worldPos.getY() + 0.5, worldPos.getZ() + 0.5);

        for (SubLevel subLevel : Sable.HELPER.getAllIntersecting(level, new BoundingBox3d(new AABB(worldPos)))) {
            subLevel.logicalPose().transformPositionInverse(probe, local);
            BlockPos localPos = BlockPos.containing(local.x, local.y, local.z);
            BlockState state = level.getBlockState(localPos);
            if (state.isAir()) {
                continue;
            }

            VoxelShape shape = state.getCollisionShape(level, localPos);
            double top = shape.isEmpty() ? 0.0 : shape.max(net.minecraft.core.Direction.Axis.Y);
            Vector3d worldTop = subLevel.logicalPose().transformPosition(
                    new Vector3d(localPos.getX() + 0.5, localPos.getY() + top, localPos.getZ() + 0.5), new Vector3d());

            return new Sample(state, localPos, worldTop.y);
        }
        return null;
    }

    /**
     * Whether any sub-level block collides with {@code worldBox}.
     *
     * <p>The box is transformed into the sub-level's local space corner by corner. For an unrotated structure
     * that is exact; for a rotated one the local box is a superset, i.e. the test is conservative (a zombie may
     * refuse to squeeze into a tight spot rather than clip through a wall).</p>
     */
    static boolean blocked(Level level, AABB worldBox) {
        for (SubLevel subLevel : Sable.HELPER.getAllIntersecting(level, new BoundingBox3d(worldBox))) {
            Vector3d local = new Vector3d();
            double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
            double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;

            for (int corner = 0; corner < 8; corner++) {
                double x = (corner & 1) == 0 ? worldBox.minX : worldBox.maxX;
                double y = (corner & 2) == 0 ? worldBox.minY : worldBox.maxY;
                double z = (corner & 4) == 0 ? worldBox.minZ : worldBox.maxZ;
                subLevel.logicalPose().transformPositionInverse(new Vector3d(x, y, z), local);
                minX = Math.min(minX, local.x);
                minY = Math.min(minY, local.y);
                minZ = Math.min(minZ, local.z);
                maxX = Math.max(maxX, local.x);
                maxY = Math.max(maxY, local.y);
                maxZ = Math.max(maxZ, local.z);
            }

            VoxelShape localBox = Shapes.create(new AABB(minX, minY, minZ, maxX, maxY, maxZ));
            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

            for (int x = (int) Math.floor(minX); x <= (int) Math.floor(maxX); x++) {
                for (int y = (int) Math.floor(minY); y <= (int) Math.floor(maxY); y++) {
                    for (int z = (int) Math.floor(minZ); z <= (int) Math.floor(maxZ); z++) {
                        cursor.set(x, y, z);
                        BlockState state = level.getBlockState(cursor);
                        if (state.isAir()) {
                            continue;
                        }
                        VoxelShape shape = state.getCollisionShape(level, cursor);
                        if (shape.isEmpty()) {
                            continue;
                        }
                        if (Shapes.joinIsNotEmpty(shape.move(x, y, z), localBox, BooleanOp.AND)) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }
}
