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
public final class HordeMusicManager {
   public static final int QUIET_ENTER = 15;
   public static final int LOUD_ENTER = 20;
   private static final int HYSTERESIS = 3;
   private static final int LINGER_TICKS = 80;
   private static final int CHECK_INTERVAL = 10;
   private static final int RESYNC_TICKS = 100;
   private static final double RADIUS = 40.0;
   private static final Map<UUID, HordeMusicManager.State> STATES = new HashMap<>();

   private HordeMusicManager() {
   }

   @SubscribeEvent
   public static void onPlayerTick(PlayerTickEvent.Post event) {
      if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 10 == 0) {
         if ((Boolean)ZombiePursuitConfig.ENABLE_MOD.get() && (Boolean)ZombiePursuitConfig.ENABLE_HORDE_MUSIC.get()) {
            HordeMusicManager.State state = STATES.computeIfAbsent(player.getUUID(), id -> new HordeMusicManager.State());
            if (player.isAlive() && !player.isSpectator() && !player.isCreative()) {
               int count = countChasers(player);
               int target = targetTier(count, state.tier);
               if (target >= state.tier) {
                  state.lowTicks = 0;
                  if (target != state.tier) {
                     setTier(player, state, target);
                  }
               } else {
                  state.lowTicks += 10;
                  if (state.lowTicks >= 80) {
                     state.lowTicks = 0;
                     setTier(player, state, target);
                  }
               }

               if (state.tier > 0) {
                  state.sinceSend += 10;
                  if (state.sinceSend >= 100) {
                     send(player, state);
                  }
               }
            } else {
               state.lowTicks = 0;
               if (state.tier != 0) {
                  setTier(player, state, 0);
               }
            }
         } else {
            HordeMusicManager.State existing = STATES.get(player.getUUID());
            if (existing != null && existing.tier != 0) {
               setTier(player, existing, 0);
            }
         }
      }
   }

   @SubscribeEvent
   public static void onPlayerDeath(LivingDeathEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         HordeMusicManager.State state = STATES.get(player.getUUID());
         if (state != null && state.tier != 0) {
            state.lowTicks = 0;
            setTier(player, state, 0);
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

   private static int targetTier(int count, int currentTier) {
      if (count >= 20) {
         return 2;
      } else if (currentTier == 2 && count >= 17) {
         return 2;
      } else if (count >= 15) {
         return 1;
      } else {
         return currentTier >= 1 && count >= 12 ? 1 : 0;
      }
   }

   private static int countChasers(ServerPlayer player) {
      return player.level()
         .getEntitiesOfClass(Zombie.class, player.getBoundingBox().inflate(40.0), z -> z.isAlive() && !z.isOnFire() && z.getTarget() == player && ZombiePursuitEvents.isChasing(z))
         .size();
   }

   private static void setTier(ServerPlayer player, HordeMusicManager.State state, int tier) {
      state.tier = tier;
      send(player, state);
   }

   private static void send(ServerPlayer player, HordeMusicManager.State state) {
      state.sinceSend = 0;
      ZombiePursuitNetwork.sendHordeMusic(player, state.tier);
   }

   private static final class State {
      int tier;
      int lowTicks;
      int sinceSend;
   }
}
