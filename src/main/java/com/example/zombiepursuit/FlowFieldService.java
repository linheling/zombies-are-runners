package com.example.zombiepursuit;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Owns the shared per-player distance fields and decides when one has to be rebuilt.
 *
 * <p>Rebuild policy is the whole trade: a field is only rebuilt when the player has crossed into a different block
 * <em>and</em> at least {@code flowFieldMinRebuildTicks} have passed since the last build. That quantisation is
 * free amortisation — a sprinting player moves 0.28 blocks per tick, so the anchor only changes every few ticks
 * anyway — and it is what keeps a rebuild from costing more than the per-zombie A* searches it replaces.</p>
 *
 * <p>Block changes mark every field in that level stale, because a door or a window that a zombie just destroyed
 * changes the edges of the graph underneath it. Stale fields are rebuilt on the next access, still rate limited.
 * That is deliberately coarse: precise incremental repair (LPA*) is only worth its complexity here if block
 * changes are frequent relative to player movement, which in this mod they are not.</p>
 */
@EventBusSubscriber(
   modid = ZombiePursuitMod.MOD_ID,
   bus = EventBusSubscriber.Bus.GAME
)
public final class FlowFieldService {
   private static final Map<ResourceKey<Level>, Map<UUID, FlowField>> FIELDS = new HashMap<>();
   private static final Map<ResourceKey<Level>, Zombie> DONORS = new HashMap<>();

   private static int builds;
   private static int expansions;
   private static int steers;
   private static int fallbacks;

   private FlowFieldService() {
   }

   /** @return the field rooted at {@code player}, or {@code null} when flow fields are switched off */
   static FlowField get(ServerLevel level, Player player, Zombie requester) {
      if (!(Boolean)ZombiePursuitConfig.ENABLE_FLOW_FIELD.get()) {
         return null;
      }

      int radius = (Integer)ZombiePursuitConfig.FLOW_FIELD_RADIUS.get();
      int maxNodes = (Integer)ZombiePursuitConfig.FLOW_FIELD_MAX_NODES.get();
      int minRebuildTicks = (Integer)ZombiePursuitConfig.FLOW_FIELD_MIN_REBUILD_TICKS.get();
      BlockPos anchor = new BlockPos(player.getBlockX(), player.getBlockY(), player.getBlockZ());
      long now = level.getGameTime();

      Map<UUID, FlowField> fields = FIELDS.computeIfAbsent(level.dimension(), key -> new HashMap<>());
      FlowField field = fields.get(player.getUUID());
      if (field == null) {
         field = new FlowField();
         fields.put(player.getUUID(), field);
         rebuild(level, player, requester, field, anchor, radius, maxNodes, now);
         return field;
      }

      boolean moved = !field.matches(anchor);
      if ((moved || field.isStale()) && now - field.builtAt() >= minRebuildTicks) {
         rebuild(level, player, requester, field, anchor, radius, maxNodes, now);
      }

      return field;
   }

   private static void rebuild(
      ServerLevel level, Player player, Zombie requester, FlowField field, BlockPos anchor, int radius, int maxNodes, long now
   ) {
      field.build(level, donor(level, requester), anchor, radius, maxNodes, now);
      builds++;
      expansions += field.expanded();
   }

   /**
    * The evaluator needs a {@link Mob} to describe the walker's hitbox, step height and pathfinding maluses; the
    * player cannot fill that role. Any live zombie works — they share one hitbox unless it is mid-crawl — so the
    * first standing one is cached per level and a crawling requester never shrinks the field for everyone else.
    */
   private static Mob donor(ServerLevel level, Zombie requester) {
      Zombie cached = DONORS.get(level.dimension());
      if (cached != null && cached.level() == level && !cached.isRemoved() && cached.getBbHeight() >= 1.9F) {
         return cached;
      }

      Zombie pick = requester.getBbHeight() >= 1.9F ? requester : null;
      if (pick == null) {
         var standing = level.getEntitiesOfClass(Zombie.class, requester.getBoundingBox().inflate(32.0), z -> z.getBbHeight() >= 1.9F);
         if (!standing.isEmpty()) {
            pick = standing.get(0);
         }
      }

      if (pick == null) {
         pick = requester;
      }

      DONORS.put(level.dimension(), pick);
      return pick;
   }

   static void noteSteer() {
      steers++;
   }

   static void noteFallback() {
      fallbacks++;
   }

   // ------------------------------------------------------------------ invalidation

   private static void invalidate(Level level) {
      Map<UUID, FlowField> fields = FIELDS.get(level.dimension());
      if (fields == null) {
         return;
      }

      for (FlowField field : fields.values()) {
         field.markStale();
      }
   }

   @SubscribeEvent
   public static void onBlockBreak(BlockEvent.BreakEvent event) {
      if (event.getLevel() instanceof ServerLevel level) {
         invalidate(level);
      }
   }

   @SubscribeEvent
   public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
      if (event.getLevel() instanceof ServerLevel level) {
         invalidate(level);
      }
   }

   @SubscribeEvent
   public static void onServerStopping(ServerStoppingEvent event) {
      FIELDS.clear();
      DONORS.clear();
      reset();
   }

   // ------------------------------------------------------------------ measurement

   private static void reset() {
      builds = 0;
      expansions = 0;
      steers = 0;
      fallbacks = 0;
   }

   @SubscribeEvent
   public static void onServerTick(ServerTickEvent.Post event) {
      if (!(Boolean)ZombiePursuitConfig.DEBUG_FLOW_FIELD.get()) {
         return;
      }

      if (!DEBUG_RATE.test(event.getServer().getTickCount())) {
         return;
      }

      int fields = 0;
      int nodes = 0;
      for (Map<UUID, FlowField> perLevel : FIELDS.values()) {
         for (FlowField field : perLevel.values()) {
            fields++;
            nodes += field.size();
         }
      }

      ZombiePursuitMod.LOG.info(
         "[flowfield] builds={} expansions={} steers={} fallbacks={} fields={} nodes={}",
         builds, expansions, steers, fallbacks, fields, nodes
      );
      reset();
   }

   /** Logs every 200 ticks (10 s) while {@code debugFlowField} is on. */
   private static final java.util.function.IntPredicate DEBUG_RATE = ticks -> ticks % 200 == 0;
}
