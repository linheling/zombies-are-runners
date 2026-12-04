package com.example.zombiepursuit;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.TagsUpdatedEvent;

/**
 * Block classification for zombie behaviour — all of it tag driven.
 *
 * <p>The 1.20.1 original asked {@code instanceof FenceBlock / WallBlock / IronBarsBlock}, which silently
 * ignored every modded fence, wall or bar. Here the classes are replaced by three data-driven tags:</p>
 *
 * <ul>
 *   <li>{@link #CLIMBABLE} — blocks a zombie can shimmy up (fences, walls, ladders, bars).</li>
 *   <li>{@link #SEE_THROUGH} — blocks a zombie can see a player through (glass, bars, fences).</li>
 *   <li>{@link #REACH_THROUGH} — thin barriers a zombie can swing through (glass, bars).</li>
 * </ul>
 *
 * <p>Defaults live in {@code data/zombies_are_runners/tags/block/*.json} and are built from the vanilla
 * ({@code minecraft:}) and NeoForge convention ({@code c:}) tags, so a mod that adds its fence to
 * {@code c:fences} (or its glass to {@code c:glass_blocks}) is picked up with no code change. A pack can
 * extend or override the three tags to teach zombies about anything else.</p>
 *
 * <p>Because tags are data, the name based fallback below stays as a second safety net for blocks that ship
 * without any tag (e.g. a modded "steel_bars" that nobody tagged).</p>
 *
 * <p><b>Results are memoised per {@link Block}.</b> {@code BlockState.is(TagKey)} is not free — the tag resolves
 * to a set that is probed linearly (the {@code climbable} tag expands to ~47 blocks and the glass tags are
 * bigger), and the collision/obstacle code asks the same handful of blocks over and over: a JFR profile of 60
 * chasing zombies put {@code BlockStateBase.is(TagKey)} plus its {@code SetN.probe} at ~23% of the whole server
 * tick. Classification only depends on the block (never on the state), so one map lookup replaces four tag
 * probes. The cache is dropped whenever tags are reloaded.</p>
 */
@EventBusSubscriber(modid = ZombiePursuitMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class ZombiePursuitTags {
    /** Blocks a zombie can climb up. */
    public static final TagKey<Block> CLIMBABLE = tag("climbable");
    /** Blocks a zombie can see a target through. */
    public static final TagKey<Block> SEE_THROUGH = tag("see_through");
    /** Thin barriers a zombie can reach/attack through. */
    public static final TagKey<Block> REACH_THROUGH = tag("reach_through");

    private static final String[] TRANSPARENT_KEYWORDS =
            {"glass", "window", "pane", "bars", "grate", "grill", "mesh", "cage", "lattice"};
    private static final String[] GLASS_KEYWORDS = {"glass", "window", "pane"};

    private static final int CLIMBABLE_BIT = 1;
    private static final int SEE_THROUGH_BIT = 1 << 1;
    private static final int REACH_THROUGH_BIT = 1 << 2;
    private static final int GLASS_BIT = 1 << 3;

    /** Block -> classification bits. */
    private static final Map<Block, Integer> FLAGS = new ConcurrentHashMap<>();

    private ZombiePursuitTags() {
    }

    private static TagKey<Block> tag(String path) {
        return TagKey.create(Registries.BLOCK,
                ResourceLocation.fromNamespaceAndPath(ZombiePursuitMod.MOD_ID, path));
    }

    /** Drops the memoised classification: tags are data and change on {@code /reload}. */
    public static void invalidate() {
        FLAGS.clear();
    }

    @SubscribeEvent
    public static void onTagsUpdated(TagsUpdatedEvent event) {
        invalidate();
    }

    private static int flags(BlockState state) {
        Block block = state.getBlock();
        Integer cached = FLAGS.get(block);
        if (cached != null) {
            return cached;
        }
        return FLAGS.computeIfAbsent(block, ZombiePursuitTags::classify);
    }

    private static int classify(Block block) {
        BlockState state = block.defaultBlockState();
        int flags = 0;
        if (state.is(CLIMBABLE)) {
            flags |= CLIMBABLE_BIT;
        }
        if (state.is(SEE_THROUGH) || matchesName(block, TRANSPARENT_KEYWORDS)) {
            flags |= SEE_THROUGH_BIT;
        }
        if (state.is(REACH_THROUGH) || matchesName(block, TRANSPARENT_KEYWORDS)) {
            flags |= REACH_THROUGH_BIT;
        }
        if (state.is(Tags.Blocks.GLASS_BLOCKS) || state.is(Tags.Blocks.GLASS_PANES)
                || matchesName(block, GLASS_KEYWORDS)) {
            flags |= GLASS_BIT;
        }
        return flags;
    }

    public static boolean isClimbable(BlockState state) {
        return (flags(state) & CLIMBABLE_BIT) != 0;
    }

    public static boolean isSeeThrough(BlockState state) {
        return (flags(state) & SEE_THROUGH_BIT) != 0;
    }

    public static boolean isReachThrough(BlockState state) {
        return (flags(state) & REACH_THROUGH_BIT) != 0;
    }

    /** Glass-like blocks: breakable while chasing, and transparent for vision. */
    public static boolean isGlass(BlockState state) {
        return (flags(state) & GLASS_BIT) != 0;
    }

    private static boolean matchesName(Block block, String[] keywords) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        String path = id == null ? "" : id.getPath();
        for (String keyword : keywords) {
            if (path.contains(keyword)) {
                return true;
            }
        }
        return false;
    }
}
