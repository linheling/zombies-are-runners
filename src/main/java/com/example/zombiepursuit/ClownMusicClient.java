package com.example.zombiepursuit;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance.Attenuation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

public final class ClownMusicClient {
   private static final float FADE_IN = 0.06F;
   private static final float FADE_OUT = 0.01F;
   private static final float TARGET_VOLUME = 1.0F;
   /**
    * How long a "playing" message keeps the theme on. The server re-sends it every gather scan (8 ticks) for every
    * clown that has music on, so this only has to cover one missed scan plus jitter — and it is what ends the theme
    * when the player walks out of range, since nobody sends a "stopped" message in that case.
    */
   private static final long HOLD_TICKS = 40L;
   /**
    * A "stopped" message is a short lease rather than an immediate stop: with two overlapping clowns, the one that
    * stops must not silence the one that is still playing, and its next heartbeat (≤8 ticks) reclaims the theme.
    */
   private static final long RELEASE_TICKS = 6L;
   private static long wantUntil;
   private static float currentVolume;
   private static ClownMusicClient.ClownThemeInstance current;

   private ClownMusicClient() {
   }

   public static void setPlaying(boolean playing) {
      wantUntil = gameTime() + (playing ? HOLD_TICKS : RELEASE_TICKS);
      if (playing) {
         ensurePlaying();
      }
   }

   private static boolean wanted() {
      return gameTime() < wantUntil;
   }

   private static long gameTime() {
      Minecraft mc = Minecraft.getInstance();
      return mc.level != null ? mc.level.getGameTime() : 0L;
   }

   public static boolean isActive() {
      return current != null && !current.isStopped() && currentVolume > 0.02F;
   }

   private static void ensurePlaying() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null) {
         if (current == null || current.isStopped() || !mc.getSoundManager().isActive(current)) {
            current = new ClownMusicClient.ClownThemeInstance(0.0F);
            mc.getSoundManager().play(current);
         }
      }
   }

   private static final class ClownThemeInstance extends AbstractTickableSoundInstance {
      ClownThemeInstance(float startVolume) {
         super((SoundEvent)ZombiePursuitSounds.CLOWN_THEME.get(), SoundSource.AMBIENT, RandomSource.create());
         this.looping = true;
         this.delay = 0;
         this.volume = startVolume;
         ClownMusicClient.currentVolume = startVolume;
         this.relative = true;
         this.attenuation = Attenuation.NONE;
      }

      public boolean canStartSilent() {
         return true;
      }

      public void tick() {
         Minecraft mc = Minecraft.getInstance();
         if (mc.level != null && mc.player != null) {
            float target = ClownMusicClient.wanted() ? 1.0F : 0.0F;
            if (this.volume < target) {
               this.volume = Math.min(target, this.volume + 0.06F);
            } else if (this.volume > target) {
               this.volume = Math.max(target, this.volume - 0.01F);
            }

            ClownMusicClient.currentVolume = this.volume;
            if (target == 0.0F && this.volume <= 0.0F) {
               this.stop();
            }
         } else {
            ClownMusicClient.wantUntil = 0L;
            ClownMusicClient.currentVolume = 0.0F;
            this.stop();
         }
      }
   }
}
