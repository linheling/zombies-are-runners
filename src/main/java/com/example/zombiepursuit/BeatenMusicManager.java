package com.example.zombiepursuit;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Zombie;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "zombies_are_runners",
   bus = EventBusSubscriber.Bus.GAME
)
public final class BeatenMusicManager {
   private static final int CHECK_INTERVAL = 10;
   private static final int LINGER_TICKS = 100;
   private static final int RESYNC_TICKS = 100;
   private static final int HYSTERESIS = 2;
   private static final Map<UUID, BeatenMusicManager.State> STATES = new HashMap<>();

   private BeatenMusicManager() {
   }

   @SubscribeEvent
   public static void onPlayerTick(PlayerTickEvent.Post event) {
      if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 10 == 0) {
         BeatenMusicManager.State state = STATES.get(player.getUUID());
         if ((Boolean)ZombiePursuitConfig.ENABLE_MOD.get()
            && (Boolean)ZombiePursuitConfig.ENABLE_BEATEN_MUSIC.get()
            && player.isAlive()
            && !player.isSpectator()
            && !player.isCreative()) {
            if (state == null) {
               state = new BeatenMusicManager.State();
               STATES.put(player.getUUID(), state);
            }

            int required = (Integer)ZombiePursuitConfig.BEATEN_MUSIC_ZOMBIES.get();
            int count = countBeating(player);
            if (!state.active) {
               if (count >= required) {
                  state.lowTicks = 0;
                  setActive(player, state, true);
               }
            } else {
               if (count >= required - 2) {
                  state.lowTicks = 0;
               } else {
                  state.lowTicks += 10;
                  if (state.lowTicks >= 100) {
                     state.lowTicks = 0;
                     setActive(player, state, false);
                     return;
                  }
               }

               state.sinceSend += 10;
               if (state.sinceSend >= 100) {
                  send(player, state);
               }
            }
         } else {
            if (state != null && state.active) {
               state.lowTicks = 0;
               setActive(player, state, false);
            }
         }
      }
   }

   @SubscribeEvent
   public static void onPlayerDeath(LivingDeathEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         BeatenMusicManager.State state = STATES.get(player.getUUID());
         if (state != null && state.active) {
            state.lowTicks = 0;
            setActive(player, state, false);
         }
      }
   }

   @SubscribeEvent
   public static void onPlayerLogout(PlayerLoggedOutEvent event) {
      STATES.remove(event.getEntity().getUUID());
   }

   @SubscribeEvent
   public static void onServerStopped(ServerStoppedEvent event) {
      STATES.clear();
   }

   private static int countBeating(ServerPlayer player) {
      double radius = (Double)ZombiePursuitConfig.BEATEN_MUSIC_RADIUS.get();
      double radiusSq = radius * radius;
      return player.level()
         .getEntitiesOfClass(Zombie.class, player.getBoundingBox().inflate(radius), z -> z.isAlive() && z.getTarget() == player && z.distanceToSqr(player) <= radiusSq)
         .size();
   }

   private static void setActive(ServerPlayer player, BeatenMusicManager.State state, boolean active) {
      state.active = active;
      send(player, state);
   }

   private static void send(ServerPlayer player, BeatenMusicManager.State state) {
      state.sinceSend = 0;
      ZombiePursuitNetwork.sendBeatenMusic(player, state.active);
   }

   private static final class State {
      boolean active;
      int lowTicks;
      int sinceSend;
   }
}
