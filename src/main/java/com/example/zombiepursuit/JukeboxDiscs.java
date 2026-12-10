package com.example.zombiepursuit;

import java.util.Iterator;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "zombies_are_runners",
   bus = EventBusSubscriber.Bus.GAME
)
public final class JukeboxDiscs {
   private static final int UNTIL_END = -1;
   private static final long INSERT_GRACE_TICKS = 3L;
   private static final int SPARKS_PER_TICK = 4;
   private static final int[][] MIDNIGHT_RIDE_SPARKS = new int[][]{{sec(1, 4), 60}, {sec(1, 20), 100}, {sec(2, 38), 60}};
   private static final int[][] ONE_BAD_MAN_SPARKS = new int[][]{{sec(0, 7), 40}, {sec(0, 46), 60}, {sec(1, 32), 60}, {sec(2, 19), -1}};
   private static final Map<ResourceKey<Level>, Map<BlockPos, JukeboxDiscs.Session>> ACTIVE = new ConcurrentHashMap<>();

   private JukeboxDiscs() {
   }

   private static int sec(int minutes, int seconds) {
      return (minutes * 60 + seconds) * 20;
   }

   @SubscribeEvent
   public static void onRightClickBlock(RightClickBlock event) {
      Level level = event.getLevel();
      if (!level.isClientSide() && !event.isCanceled() && (Boolean)ZombiePursuitConfig.ENABLE_MOD.get()) {
         Item item = event.getItemStack().getItem();
         if (ZombiePursuitItems.lengthOf(item) >= 0) {
            BlockPos pos = event.getPos();
            BlockState state = level.getBlockState(pos);
            if (state.is(Blocks.JUKEBOX) && !(Boolean)state.getValue(JukeboxBlock.HAS_RECORD)) {
               ACTIVE.computeIfAbsent(level.dimension(), k -> new ConcurrentHashMap<>()).put(pos.immutable(), new JukeboxDiscs.Session(level.getGameTime(), item));
            }
         }
      }
   }

   @SubscribeEvent
   public static void onLevelTick(LevelTickEvent.Post event) {
      if (event.getLevel() instanceof ServerLevel level) {
         Map<BlockPos, JukeboxDiscs.Session> map = ACTIVE.get(level.dimension());
         if (!(Boolean)ZombiePursuitConfig.ENABLE_MOD.get()) {
            // The master switch is the control arm of every performance comparison, so it has to stop the sessions
            // that are already running too — otherwise a disc inserted before the switch was thrown keeps spawning
            // its horde with the mod "off".
            if (map != null && !map.isEmpty()) {
               map.clear();
            }

            return;
         }

         if (map != null && !map.isEmpty()) {
            long now = level.getGameTime();
            Iterator<Entry<BlockPos, JukeboxDiscs.Session>> it = map.entrySet().iterator();

            while (it.hasNext()) {
               Entry<BlockPos, JukeboxDiscs.Session> entry = it.next();
               BlockPos pos = entry.getKey();
               JukeboxDiscs.Session session = entry.getValue();
               long age = now - session.start;
               int length = ZombiePursuitItems.lengthOf(session.disc);
               if (!level.isLoaded(pos)) {
                  it.remove();
               } else {
                  BlockState state = level.getBlockState(pos);
                  boolean hasRecord = state.is(Blocks.JUKEBOX) && (Boolean)state.getValue(JukeboxBlock.HAS_RECORD);
                  if (!hasRecord) {
                     if (age > 3L) {
                        it.remove();
                     }
                  } else if (age > (long)length) {
                     it.remove();
                  } else if (session.disc == ZombiePursuitItems.RE_YOUR_BRAINS_DISC.get()) {
                     if (!session.hordeDone && age >= 860L) {
                        session.hordeDone = true;
                        DiscHorde.spawnHorde(level, pos, now);
                     }
                  } else if (session.disc == ZombiePursuitItems.MIDNIGHT_RIDE_DISC.get()) {
                     tickSparks(level, pos, age, length, MIDNIGHT_RIDE_SPARKS);
                  } else if (session.disc == ZombiePursuitItems.ONE_BAD_MAN_DISC.get()) {
                     tickSparks(level, pos, age, length, ONE_BAD_MAN_SPARKS);
                  }
               }
            }
         }
      }
   }

   @SubscribeEvent
   public static void onServerStopping(ServerStoppingEvent event) {
      ACTIVE.clear();
   }

   private static void tickSparks(ServerLevel level, BlockPos pos, long age, int songLength, int[][] windows) {
      for (int[] window : windows) {
         long start = (long)window[0];
         long end = window[1] == -1 ? (long)songLength : start + (long)window[1];
         if (age >= start && age < end) {
            level.sendParticles(
               ParticleTypes.ELECTRIC_SPARK, (double)pos.getX() + 0.5, (double)pos.getY() + 1.05, (double)pos.getZ() + 0.5, 4, 0.3, 0.1, 0.3, 0.15
            );
            return;
         }
      }
   }

   private static final class Session {
      final long start;
      final Item disc;
      boolean hordeDone;

      Session(long start, Item disc) {
         this.start = start;
         this.disc = disc;
      }
   }
}
