package com.example.zombiepursuit;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance.Attenuation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

public final class BeatenMusicClient {
   private static final float FADE_IN = 0.01F;
   private static final float FADE_OUT = 0.012F;
   private static boolean wantPlay;
   private static float currentVolume;
   private static BeatenMusicClient.BeatenThemeInstance current;

   private BeatenMusicClient() {
   }

   public static void setPlaying(boolean playing) {
      wantPlay = playing && (Boolean)ZombiePursuitConfig.ENABLE_BEATEN_MUSIC.get();
      if (wantPlay) {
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
            current = new BeatenMusicClient.BeatenThemeInstance(0.0F);
            mc.getSoundManager().play(current);
         }
      }
   }

   private static final class BeatenThemeInstance extends AbstractTickableSoundInstance {
      BeatenThemeInstance(float startVolume) {
         super((SoundEvent)ZombiePursuitSounds.BEATEN_THEME.get(), SoundSource.AMBIENT, RandomSource.create());
         this.looping = true;
         this.delay = 0;
         this.volume = startVolume;
         BeatenMusicClient.currentVolume = startVolume;
         this.relative = true;
         this.attenuation = Attenuation.NONE;
      }

      public boolean canStartSilent() {
         return true;
      }

      public void tick() {
         Minecraft mc = Minecraft.getInstance();
         if (mc.level != null && mc.player != null) {
            float target = BeatenMusicClient.wantPlay && !ClownMusicClient.isActive()
               ? ((Double)ZombiePursuitConfig.BEATEN_MUSIC_VOLUME.get()).floatValue()
               : 0.0F;
            if (this.volume < target) {
               this.volume = Math.min(target, this.volume + 0.01F);
            } else if (this.volume > target) {
               this.volume = Math.max(target, this.volume - 0.012F);
            }

            BeatenMusicClient.currentVolume = this.volume;
            if (!BeatenMusicClient.wantPlay && this.volume <= 0.0F) {
               this.stop();
            }
         } else {
            BeatenMusicClient.wantPlay = false;
            BeatenMusicClient.currentVolume = 0.0F;
            this.stop();
         }
      }
   }
}
