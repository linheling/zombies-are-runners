package com.example.zombiepursuit;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

/**
 * One distance field, rooted at the player, over vanilla's own walkability graph.
 *
 * <p>The point is amortisation, not a different notion of walkability. {@code PathFinder} rebuilds the same
 * walkability information once per zombie per dispatch, and the budget it is handed (560 nodes for a 35 block
 * follow range) truncates the answer after roughly eleven blocks — so a pack of runners chasing one player pays
 * for the same corridor sixty times and still only gets a partial path. One Dijkstra from the player pays for
 * that corridor once and every zombie reads its own gradient out of it.</p>
 *
 * <p>The cost model is copied verbatim from {@code PathFinder.findPath}:
 * {@code g(v) = g(u) + u.distanceTo(v) + v.costMalus}. The neighbours come from {@code WalkNodeEvaluator}, so
 * jumping, falling, water, doors and fences are decided by vanilla rather than re-implemented here.</p>
 *
 * <p><b>Direction.</b> The field is expanded outward from the player, so it holds "cost from the player", while a
 * zombie needs "cost to the player". Minecraft's path costs are not symmetric (a drop is not a climb), so the
 * route is re-validated in the zombie's own direction before it is handed out — see {@link #validate}.</p>
 */
final class FlowField {
   private final Long2ObjectOpenHashMap<Cell> cells = new Long2ObjectOpenHashMap<>();
   private final PriorityQueue<Entry> open = new PriorityQueue<>(Comparator.comparingDouble(e -> (double) e.g));
   private final Node[] buffer = new Node[32];
   private final WalkNodeEvaluator builder = new WalkNodeEvaluator();
   private final WalkNodeEvaluator verifier = new WalkNodeEvaluator();

   private BlockPos min;
   private BlockPos max;
   private BlockPos anchor;
   private PathNavigationRegion region;
   private int expanded;
   private long builtAt;
   private boolean stale;

   private static final class Cell {
      float g;
      long parent;
      boolean seed;
   }

   private static final class Entry {
      final long pos;
      final float g;

      Entry(long pos, float g) {
         this.pos = pos;
         this.g = g;
      }
   }

   FlowField() {
   }

   boolean matches(BlockPos anchorPos) {
      return this.anchor != null && this.anchor.equals(anchorPos);
   }

   boolean isStale() {
      return this.stale;
   }

   void markStale() {
      this.stale = true;
   }

   long builtAt() {
      return this.builtAt;
   }

   int expanded() {
      return this.expanded;
   }

   int size() {
      return this.cells.size();
   }

   /**
    * Rebuilds the field. Nodes are stored as packed long positions and hand-copied out of the evaluator, because
    * {@code WalkNodeEvaluator} pools and reuses its {@link Node} instances for the whole call.
    */
   void build(Level level, Mob donor, BlockPos anchorPos, int radius, int maxNodes, long tick) {
      this.cells.clear();
      this.open.clear();
      this.anchor = anchorPos;
      this.expanded = 0;
      this.builtAt = tick;
      this.stale = false;
      this.min = anchorPos.offset(-radius, -radius, -radius);
      this.max = anchorPos.offset(radius, radius, radius);
      this.region = new PathNavigationRegion(level, this.min, this.max);

      this.builder.prepare(this.region, donor);
      try {
         // The player is not a Mob (Player extends LivingEntity, not Mob), so WalkNodeEvaluator#getStart cannot be
         // reused for the root. Seed the whole player column instead and let the first real standing node win.
         int px = anchorPos.getX();
         int pz = anchorPos.getZ();
         int py = anchorPos.getY();
         this.seed(px, py, pz);
         this.seed(px, py - 1, pz);
         this.seed(px, py + 1, pz);

         while (!this.open.isEmpty() && this.expanded < maxNodes) {
            Entry entry = this.open.poll();
            Cell cell = this.cells.get(entry.pos);
            // Lazy deletion: a cheaper entry for the same node was already processed.
            if (cell == null || cell.g < entry.g) {
               continue;
            }

            this.expanded++;
            Node node = new Node(BlockPos.getX(entry.pos), BlockPos.getY(entry.pos), BlockPos.getZ(entry.pos));
            int count = this.builder.getNeighbors(this.buffer, node);
            for (int i = 0; i < count; i++) {
               Node neighbour = this.buffer[i];
               if (neighbour.costMalus < 0.0F || !this.inBounds(neighbour.x, neighbour.y, neighbour.z)) {
                  continue;
               }

               float next = cell.g + node.distanceTo(neighbour) + neighbour.costMalus;
               long key = BlockPos.asLong(neighbour.x, neighbour.y, neighbour.z);
               Cell existing = this.cells.get(key);
               if (existing == null) {
                  Cell fresh = new Cell();
                  fresh.g = next;
                  fresh.parent = entry.pos;
                  this.cells.put(key, fresh);
                  this.open.add(new Entry(key, next));
               } else if (next + 1.0E-4F < existing.g) {
                  existing.g = next;
                  existing.parent = entry.pos;
                  this.open.add(new Entry(key, next));
               }
            }
         }
      } finally {
         this.builder.done();
      }
   }

   private void seed(int x, int y, int z) {
      long key = BlockPos.asLong(x, y, z);
      if (this.cells.containsKey(key)) {
         return;
      }

      Cell cell = new Cell();
      cell.g = 0.0F;
      cell.seed = true;
      this.cells.put(key, cell);
      this.open.add(new Entry(key, 0.0F));
   }

   private boolean inBounds(int x, int y, int z) {
      return x >= this.min.getX() && x <= this.max.getX()
            && y >= this.min.getY() && y <= this.max.getY()
            && z >= this.min.getZ() && z <= this.max.getZ();
   }

   /**
    * Walks the parent chain from {@code from} toward the player.
    *
    * @return waypoints with the immediate next step first, or {@code null} when this position has no field value
    */
   List<BlockPos> route(BlockPos from, int maxSteps) {
      Cell first = this.cells.get(from.asLong());
      if (first == null) {
         return null;
      }

      List<BlockPos> out = new ArrayList<>(Math.min(maxSteps, 24));
      long cursor = from.asLong();
      float cursorG = first.g;
      for (int i = 0; i < maxSteps; i++) {
         Cell cell = this.cells.get(cursor);
         if (cell == null || cell.seed) {
            break;
         }

         long parent = cell.parent;
         Cell parentCell = this.cells.get(parent);
         // Every edge costs at least one block of distance, so a real parent chain strictly decreases. A chain that
         // does not is a torn field (block change mid-build) and is better abandoned than followed.
         if (parentCell == null || parentCell.g >= cursorG) {
            break;
         }

         out.add(BlockPos.of(parent));
         cursor = parent;
         cursorG = parentCell.g;
      }

      return out;
   }

   /**
    * Re-checks a route in the zombie's own direction.
    *
    * <p>The field was expanded outward from the player, so an edge on it is legal for the mob the field was built
    * for <em>travelling away from</em> the player. Dropping off a ledge is legal, climbing back up may not be. This
    * walks the route once with the asking zombie's own evaluator and refuses any step it could not actually take.</p>
    */
   boolean validate(Mob mob, List<BlockPos> route) {
      if (this.region == null || route.isEmpty()) {
         return false;
      }

      this.verifier.prepare(this.region, mob);
      try {
         int curX = mob.getBlockX();
         int curY = Mth.floor(mob.getY() + 0.5);
         int curZ = mob.getBlockZ();
         for (BlockPos step : route) {
            int count = this.verifier.getNeighbors(this.buffer, new Node(curX, curY, curZ));
            boolean legal = false;
            for (int i = 0; i < count; i++) {
               Node neighbour = this.buffer[i];
               if (neighbour.x == step.getX() && neighbour.y == step.getY() && neighbour.z == step.getZ() && neighbour.costMalus >= 0.0F) {
                  legal = true;
                  break;
               }
            }

            if (!legal) {
               return false;
            }

            curX = step.getX();
            curY = step.getY();
            curZ = step.getZ();
         }

         return true;
      } finally {
         this.verifier.done();
      }
   }
}
