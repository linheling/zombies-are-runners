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
   private static boolean wantPlay;
   private static float currentVolume;
   private static ClownMusicClient.ClownThemeInstance current;

   private ClownMusicClient() {
   }

   public static void setPlaying(boolean playing) {
      wantPlay = playing;
      if (playing) {
         ensurePlaying();
      }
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
            float target = ClownMusicClient.wantPlay ? 1.0F : 0.0F;
            if (this.volume < target) {
               this.volume = Math.min(target, this.volume + 0.06F);
            } else if (this.volume > target) {
               this.volume = Math.max(target, this.volume - 0.01F);
            }

            ClownMusicClient.currentVolume = this.volume;
            if (!ClownMusicClient.wantPlay && this.volume <= 0.0F) {
               this.stop();
            }
         } else {
            ClownMusicClient.wantPlay = false;
            ClownMusicClient.currentVolume = 0.0F;
            this.stop();
         }
      }
   }
}
