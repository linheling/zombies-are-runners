package com.example.zombiepursuit;

import net.neoforged.neoforge.common.Tags.Biomes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance.Attenuation;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.tags.BiomeTags;

public final class HordeMusicClient {
   private static final float FADE_IN_PER_TICK = 0.02F;
   private static final float FADE_OUT_PER_TICK = 0.01F;
   private static int tier;
   private static HordeMusicClient.Track track = HordeMusicClient.Track.NORMAL;
   private static HordeMusicClient.HordeMusicInstance current;

   private HordeMusicClient() {
   }

   public static void setState(int newTier) {
      if (!(Boolean)ZombiePursuitConfig.ENABLE_HORDE_MUSIC.get()) {
         tier = 0;
         track = HordeMusicClient.Track.NORMAL;
         if (current != null) {
            Minecraft.getInstance().getSoundManager().stop(current);
            current = null;
         }
      } else {
         tier = newTier;
         Minecraft mc = Minecraft.getInstance();
         HordeMusicClient.Track newTrack = resolveTrack(mc);
         boolean trackChanged = newTrack != track;
         track = newTrack;
         if (newTier > 0) {
            boolean instanceMissing = current == null || current.isStopped() || !mc.getSoundManager().isActive(current);
            if (instanceMissing) {
               current = new HordeMusicClient.HordeMusicInstance(track, 0.0F);
               mc.getSoundManager().play(current);
            } else {
               if (trackChanged) {
                  float carryVolume = current.getVolume();
                  mc.getSoundManager().stop(current);
                  current = new HordeMusicClient.HordeMusicInstance(track, carryVolume);
                  mc.getSoundManager().play(current);
               }
            }
         }
      }
   }

   private static HordeMusicClient.Track resolveTrack(Minecraft mc) {
      if (mc.level != null && mc.player != null) {
         Holder<Biome> biome = mc.level.getBiome(mc.player.blockPosition());
         if (biome.is(Biomes.IS_DESERT) || biome.is(BiomeTags.IS_BADLANDS)) {
            return HordeMusicClient.Track.DESERT;
         } else if (biome.is(Biomes.IS_SNOWY)) {
            return HordeMusicClient.Track.COLD;
         } else if (biome.is(Biomes.IS_SWAMP)) {
            return HordeMusicClient.Track.SWAMP;
         } else if (biome.is(BiomeTags.IS_JUNGLE)) {
            return HordeMusicClient.Track.JUNGLE;
         } else if (biome.is(BiomeTags.IS_TAIGA)) {
            return HordeMusicClient.Track.FOREST;
         } else {
            return mc.level.isRaining() ? HordeMusicClient.Track.RAIN : HordeMusicClient.Track.NORMAL;
         }
      } else {
         return HordeMusicClient.Track.NORMAL;
      }
   }

   private static float targetVolume() {
      if (!(Boolean)ZombiePursuitConfig.ENABLE_HORDE_MUSIC.get()) {
         return 0.0F;
      } else if (ClownMusicClient.isActive()) {
         return 0.0F;
      } else {
         return switch (tier) {
            case 1 -> ((Double)ZombiePursuitConfig.QUIET_MUSIC_VOLUME.get()).floatValue();
            case 2 -> ((Double)ZombiePursuitConfig.LOUD_MUSIC_VOLUME.get()).floatValue();
            default -> 0.0F;
         };
      }
   }

   private static final class HordeMusicInstance extends AbstractTickableSoundInstance {
      HordeMusicInstance(HordeMusicClient.Track track, float startVolume) {
         super(trackFor(track), SoundSource.AMBIENT, RandomSource.create());
         this.looping = true;
         this.delay = 0;
         this.volume = startVolume;
         this.relative = true;
         this.attenuation = Attenuation.NONE;
      }

      private static SoundEvent trackFor(HordeMusicClient.Track track) {
         return switch (track) {
            case DESERT -> (SoundEvent)ZombiePursuitSounds.DESERT_HORDE_THEME.get();
            case COLD -> (SoundEvent)ZombiePursuitSounds.COLD_HORDE_THEME.get();
            case SWAMP -> (SoundEvent)ZombiePursuitSounds.SWAMP_HORDE_THEME.get();
            case JUNGLE -> (SoundEvent)ZombiePursuitSounds.JUNGLE_HORDE_THEME.get();
            case FOREST -> (SoundEvent)ZombiePursuitSounds.FOREST_HORDE_THEME.get();
            case RAIN -> (SoundEvent)ZombiePursuitSounds.RAIN_HORDE_THEME.get();
            case NORMAL -> (SoundEvent)ZombiePursuitSounds.HORDE_THEME.get();
         };
      }

      public boolean canStartSilent() {
         return true;
      }

      public void tick() {
         Minecraft mc = Minecraft.getInstance();
         if (mc.level != null && mc.player != null) {
            float target = HordeMusicClient.targetVolume();
            float fadeOut = ClownMusicClient.isActive() ? 0.05F : 0.01F;
            if (this.volume < target) {
               this.volume = Math.min(target, this.volume + 0.02F);
            } else if (this.volume > target) {
               this.volume = Math.max(target, this.volume - fadeOut);
            }

            if (target <= 0.0F && this.volume <= 0.0F) {
               this.stop();
            }
         } else {
            HordeMusicClient.tier = 0;
            this.stop();
         }
      }
   }

   private static enum Track {
      NORMAL,
      DESERT,
      COLD,
      SWAMP,
      JUNGLE,
      FOREST,
      RAIN;
   }
}
