package dev.zenith.feature.scene;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance.Attenuation;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.levelgen.SingleThreadedRandomSource;

final class DropSceneSound {
   private static final List<DropSceneSound.Cue> NECRON = List.of(
      new DropSceneSound.Cue(0, () -> SoundEvents.BEACON_ACTIVATE, 1.25F, 0.44F),
      new DropSceneSound.Cue(120, () -> SoundEvents.WARDEN_HEARTBEAT, 0.85F, 0.87F),
      new DropSceneSound.Cue(320, () -> SoundEvents.SLIME_SQUISH_SMALL, 0.78F, 0.32F, 2),
      new DropSceneSound.Cue(730, () -> SoundEvents.BEACON_POWER_SELECT, 0.75F, 0.64F),
      new DropSceneSound.Cue(760, () -> SoundEvents.WARDEN_HEARTBEAT, 1.0F, 0.83F, 2),
      new DropSceneSound.Cue(1030, () -> SoundEvents.SLIME_SQUISH_SMALL, 1.1F, 0.38F, 4),
      new DropSceneSound.Cue(1360, () -> SoundEvents.BEACON_POWER_SELECT, 1.0F, 0.68F),
      new DropSceneSound.Cue(1360, () -> SoundEvents.WARDEN_HEARTBEAT, 1.18F, 0.86F, 3),
      new DropSceneSound.Cue(1480, () -> SoundEvents.WARDEN_SONIC_CHARGE, 1.18F, 0.58F),
      new DropSceneSound.Cue(1910, () -> SoundEvents.BEACON_POWER_SELECT, 1.5F, 0.74F),
      new DropSceneSound.Cue(1920, () -> SoundEvents.WARDEN_HEARTBEAT, 1.35F, 0.86F, 4),
      new DropSceneSound.Cue(2320, () -> SoundEvents.VAULT_OPEN_SHUTTER, 0.8F, 0.84F),
      new DropSceneSound.Cue(2320, () -> SoundEvents.RESPAWN_ANCHOR_SET_SPAWN, 1.28F, 0.57F),
      new DropSceneSound.Cue(2600, () -> SoundEvents.ENDER_EYE_LAUNCH, 1.6F, 0.65F),
      new DropSceneSound.Cue(3000, () -> SoundEvents.WARDEN_SONIC_BOOM, 1.05F, 0.83F),
      new DropSceneSound.Cue(3000, () -> SoundEvents.SLIME_SQUISH, 0.76F, 0.55F, 3),
      new DropSceneSound.Cue(3090, () -> SoundEvents.PLAYER_LEVELUP, 1.06F, 0.62F),
      new DropSceneSound.Cue(3460, () -> SoundEvents.AMETHYST_BLOCK_CHIME, 1.32F, 0.72F),
      new DropSceneSound.Cue(3940, () -> SoundEvents.EXPERIENCE_ORB_PICKUP, 1.5F, 0.46F),
      new DropSceneSound.Cue(4310, () -> SoundEvents.AMETHYST_BLOCK_CHIME, 1.67F, 0.53F)
   );
   private static final List<DropSceneSound.Cue> EGG = List.of(
      new DropSceneSound.Cue(0, () -> SoundEvents.BEACON_ACTIVATE, 0.86F, 0.5F, 1),
      new DropSceneSound.Cue(265, () -> SoundEvents.WARDEN_HEARTBEAT, 0.85F, 0.74F, 1),
      new DropSceneSound.Cue(340, () -> SoundEvents.AMETHYST_BLOCK_RESONATE, 0.75F, 0.72F, 1),
      new DropSceneSound.Cue(530, () -> SoundEvents.ENDER_EYE_LAUNCH, 0.92F, 0.38F, 1),
      new DropSceneSound.Cue(1020, () -> SoundEvents.WARDEN_HEARTBEAT, 1.0F, 0.73F, 2),
      new DropSceneSound.Cue(1090, () -> SoundEvents.BEACON_POWER_SELECT, 0.75F, 0.62F, 1),
      new DropSceneSound.Cue(1090, () -> SoundEvents.AMETHYST_BLOCK_CHIME, 0.75F, 0.36F, 1),
      new DropSceneSound.Cue(1600, () -> SoundEvents.WARDEN_HEARTBEAT, 1.15F, 0.78F, 3),
      new DropSceneSound.Cue(1670, () -> SoundEvents.BEACON_POWER_SELECT, 1.0F, 0.64F, 1),
      new DropSceneSound.Cue(1670, () -> SoundEvents.AMETHYST_BLOCK_CHIME, 1.0F, 0.44F, 1),
      new DropSceneSound.Cue(1750, () -> SoundEvents.WARDEN_SONIC_CHARGE, 1.18F, 0.51F, 1),
      new DropSceneSound.Cue(2180, () -> SoundEvents.WARDEN_HEARTBEAT, 1.33F, 0.82F, 4),
      new DropSceneSound.Cue(2250, () -> SoundEvents.BEACON_POWER_SELECT, 1.5F, 0.7F, 1),
      new DropSceneSound.Cue(2250, () -> SoundEvents.AMETHYST_BLOCK_CHIME, 1.5F, 0.46F, 1),
      new DropSceneSound.Cue(2410, () -> SoundEvents.VAULT_OPEN_SHUTTER, 0.94F, 0.84F, 1),
      new DropSceneSound.Cue(2410, () -> SoundEvents.RESPAWN_ANCHOR_SET_SPAWN, 1.19F, 0.61F, 1),
      new DropSceneSound.Cue(2670, () -> SoundEvents.ENDER_EYE_LAUNCH, 1.38F, 0.64F, 1),
      new DropSceneSound.Cue(3060, () -> SoundEvents.AMETHYST_BLOCK_RESONATE, 1.5F, 0.51F, 1),
      new DropSceneSound.Cue(3240, () -> SoundEvents.WARDEN_SONIC_BOOM, 0.97F, 0.76F, 1),
      new DropSceneSound.Cue(3240, () -> SoundEvents.END_PORTAL_SPAWN, 1.69F, 0.28F, 1),
      new DropSceneSound.Cue(3320, () -> SoundEvents.PLAYER_LEVELUP, 1.03F, 0.58F, 1),
      new DropSceneSound.Cue(3580, () -> SoundEvents.AMETHYST_BLOCK_CHIME, 1.0F, 0.58F, 1),
      new DropSceneSound.Cue(3870, () -> SoundEvents.EXPERIENCE_ORB_PICKUP, 1.25F, 0.35F, 1),
      new DropSceneSound.Cue(4200, () -> SoundEvents.AMETHYST_BLOCK_RESONATE, 1.5F, 0.86F, 1),
      new DropSceneSound.Cue(4200, () -> SoundEvents.EXPERIENCE_ORB_PICKUP, 1.5F, 0.51F, 1),
      new DropSceneSound.Cue(4600, () -> SoundEvents.AMETHYST_BLOCK_CHIME, 1.5F, 0.51F, 1),
      new DropSceneSound.Cue(5070, () -> SoundEvents.AMETHYST_BLOCK_CHIME, 2.0F, 0.28F, 1)
   );
   private static final List<DropSceneSound.TimedSound> timedSounds = new ArrayList<>();
   private static SimpleSoundInstance sceneTrack;

   private DropSceneSound() {
   }

   private static List<DropSceneSound.Cue> cues(DropScene.Kind kind) {
      return switch (kind) {
         case NECRON -> NECRON;
         case EGG -> EGG;
         case PHOENIX -> List.of();
         case VOID -> List.of(
            new DropSceneSound.Cue(0, () -> SoundEvents.PORTAL_TRIGGER, 1.4F, 0.35F),
            new DropSceneSound.Cue(950, () -> SoundEvents.ENDER_EYE_LAUNCH, 0.7F, 0.8F),
            new DropSceneSound.Cue(1200, () -> SoundEvents.END_PORTAL_SPAWN, 1.25F, 0.3F),
            new DropSceneSound.Cue(1200, () -> SoundEvents.ENDERMAN_TELEPORT, 0.6F, 0.6F),
            new DropSceneSound.Cue(1320, () -> SoundEvents.BEACON_ACTIVATE, 1.3F, 0.6F)
         );
         case HEART -> List.of(
            new DropSceneSound.Cue(0, () -> SoundEvents.ZOMBIE_AMBIENT, 0.5F, 0.7F),
            new DropSceneSound.Cue(200, () -> SoundEvents.WARDEN_HEARTBEAT, 0.85F, 1.0F),
            new DropSceneSound.Cue(850, () -> SoundEvents.WARDEN_HEARTBEAT, 0.92F, 1.0F),
            new DropSceneSound.Cue(850, () -> SoundEvents.SCULK_BLOCK_SPREAD, 0.6F, 0.8F),
            new DropSceneSound.Cue(1380, () -> SoundEvents.WARDEN_HEARTBEAT, 1.0F, 1.0F),
            new DropSceneSound.Cue(1380, () -> SoundEvents.CHAIN_PLACE, 0.6F, 1.0F),
            new DropSceneSound.Cue(1380, () -> SoundEvents.IRON_TRAPDOOR_CLOSE, 0.6F, 0.7F),
            new DropSceneSound.Cue(1800, () -> SoundEvents.WARDEN_HEARTBEAT, 1.1F, 1.0F),
            new DropSceneSound.Cue(1800, () -> SoundEvents.BONE_BLOCK_PLACE, 0.7F, 1.0F),
            new DropSceneSound.Cue(2130, () -> SoundEvents.WARDEN_HEARTBEAT, 1.2F, 1.0F),
            new DropSceneSound.Cue(2130, () -> SoundEvents.BONE_BLOCK_PLACE, 0.85F, 1.0F),
            new DropSceneSound.Cue(2400, () -> SoundEvents.WARDEN_HEARTBEAT, 1.35F, 1.0F),
            new DropSceneSound.Cue(2400, () -> SoundEvents.BONE_BLOCK_PLACE, 1.0F, 1.0F),
            new DropSceneSound.Cue(2600, () -> SoundEvents.WARDEN_SONIC_CHARGE, 1.5F, 0.5F),
            new DropSceneSound.Cue(2950, () -> (SoundEvent)SoundEvents.GENERIC_EXPLODE.value(), 0.8F, 0.55F),
            new DropSceneSound.Cue(2950, () -> SoundEvents.DEEPSLATE_BREAK, 0.6F, 1.0F),
            new DropSceneSound.Cue(2950, () -> SoundEvents.WARDEN_HEARTBEAT, 0.8F, 1.0F),
            new DropSceneSound.Cue(3260, () -> SoundEvents.WARDEN_HEARTBEAT, 0.95F, 1.0F),
            new DropSceneSound.Cue(3560, () -> SoundEvents.TOTEM_USE, 1.15F, 0.35F),
            new DropSceneSound.Cue(3560, () -> SoundEvents.PLAYER_LEVELUP, 1.0F, 0.5F),
            new DropSceneSound.Cue(3720, () -> SoundEvents.AMETHYST_BLOCK_CHIME, 1.2F, 1.0F),
            new DropSceneSound.Cue(4340, () -> SoundEvents.WARDEN_HEARTBEAT, 1.0F, 0.9F),
            new DropSceneSound.Cue(5120, () -> SoundEvents.WARDEN_HEARTBEAT, 1.0F, 0.7F)
         );
         case JUDGEMENT -> List.of(
            new DropSceneSound.Cue(0, () -> SoundEvents.PORTAL_AMBIENT, 1.3F, 0.4F),
            new DropSceneSound.Cue(250, () -> SoundEvents.ENDERMAN_STARE, 1.0F, 0.55F),
            new DropSceneSound.Cue(1050, () -> SoundEvents.ENDERMAN_SCREAM, 1.2F, 0.4F),
            new DropSceneSound.Cue(1250, () -> SoundEvents.ENDERMAN_TELEPORT, 0.8F, 0.9F),
            new DropSceneSound.Cue(1250, () -> SoundEvents.BEACON_ACTIVATE, 1.4F, 0.5F),
            new DropSceneSound.Cue(1330, () -> SoundEvents.AMETHYST_BLOCK_CHIME, 0.8F, 0.8F)
         );
         case FROZEN -> List.of(
            new DropSceneSound.Cue(0, () -> SoundEvents.BEACON_ACTIVATE, 1.5F, 0.5F),
            new DropSceneSound.Cue(560, () -> SoundEvents.AMETHYST_BLOCK_CHIME, 0.8F, 1.0F),
            new DropSceneSound.Cue(960, () -> SoundEvents.AMETHYST_BLOCK_CHIME, 1.0F, 1.0F),
            new DropSceneSound.Cue(1330, () -> SoundEvents.AMETHYST_BLOCK_CHIME, 1.2F, 1.0F),
            new DropSceneSound.Cue(1640, () -> SoundEvents.AMETHYST_BLOCK_CHIME, 1.4F, 1.0F),
            new DropSceneSound.Cue(1950, () -> SoundEvents.POWDER_SNOW_PLACE, 0.8F, 1.0F),
            new DropSceneSound.Cue(2380, () -> SoundEvents.TURTLE_EGG_CRACK, 0.6F, 0.9F),
            new DropSceneSound.Cue(2650, () -> SoundEvents.TURTLE_EGG_CRACK, 0.8F, 1.0F),
            new DropSceneSound.Cue(2960, () -> SoundEvents.GLASS_BREAK, 0.7F, 1.0F),
            new DropSceneSound.Cue(2960, () -> SoundEvents.PLAYER_HURT_FREEZE, 0.9F, 0.6F),
            new DropSceneSound.Cue(3050, () -> SoundEvents.END_PORTAL_SPAWN, 1.8F, 0.25F),
            new DropSceneSound.Cue(3200, () -> SoundEvents.AMETHYST_CLUSTER_BREAK, 1.3F, 1.0F)
         );
         case WARDEN -> List.of(
            new DropSceneSound.Cue(330, () -> SoundEvents.SCULK_SHRIEKER_SHRIEK, 0.8F, 0.45F),
            new DropSceneSound.Cue(330, () -> SoundEvents.WARDEN_HEARTBEAT, 1.0F, 1.0F),
            new DropSceneSound.Cue(1130, () -> SoundEvents.SCULK_SHRIEKER_SHRIEK, 0.95F, 0.5F),
            new DropSceneSound.Cue(1730, () -> SoundEvents.SCULK_SHRIEKER_SHRIEK, 1.1F, 0.55F),
            new DropSceneSound.Cue(2180, () -> SoundEvents.SCULK_SHRIEKER_SHRIEK, 1.3F, 0.65F),
            new DropSceneSound.Cue(2180, () -> SoundEvents.WARDEN_SONIC_CHARGE, 1.3F, 0.6F),
            new DropSceneSound.Cue(2750, () -> SoundEvents.SCULK_BLOCK_SPREAD, 0.7F, 1.0F),
            new DropSceneSound.Cue(3430, () -> SoundEvents.WARDEN_SONIC_BOOM, 1.0F, 0.65F),
            new DropSceneSound.Cue(3430, () -> SoundEvents.SCULK_SHRIEKER_BREAK, 0.8F, 1.0F),
            new DropSceneSound.Cue(3800, () -> SoundEvents.BEACON_ACTIVATE, 1.2F, 0.6F)
         );
      };
   }

   static void stopTrack() {
      if (!timedSounds.isEmpty()) {
         SoundManager sounds = Minecraft.getInstance().getSoundManager();

         for (DropSceneSound.TimedSound sound : timedSounds) {
            sounds.stop(sound);
         }

         timedSounds.clear();
      }

      if (sceneTrack != null) {
         Minecraft.getInstance().getSoundManager().stop(sceneTrack);
         sceneTrack = null;
      }
   }

   static void play(DropScene.Kind kind, long from, long to) {
      if (to > from) {
         SoundManager sounds = Minecraft.getInstance().getSoundManager();
         if (kind == DropScene.Kind.PHOENIX) {
            if (from < 0L && (float)to < 11000.0F) {
               Identifier id = Identifier.fromNamespaceAndPath("zenith", "phoenix_drop");
               sceneTrack = SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(id), 1.0F, 1.0F);
               sounds.play(sceneTrack);
            }
         } else {
            for (DropSceneSound.Cue c : cues(kind)) {
               if (c.at() > from && c.at() <= to) {
                  if (kind != DropScene.Kind.NECRON && kind != DropScene.Kind.EGG) {
                     sounds.play(SimpleSoundInstance.forUI(c.sound().get(), c.pitch(), c.volume()));
                  } else {
                     DropSceneSound.TimedSound sound = new DropSceneSound.TimedSound(c, to, kind == DropScene.Kind.EGG ? 6440 : 5800);
                     timedSounds.add(sound);
                     sounds.play(sound);
                  }
               }
            }
         }
      }
   }

   private record Cue(int at, Supplier<SoundEvent> sound, float pitch, float volume, int variant) {
      Cue(int at, Supplier<SoundEvent> sound, float pitch, float volume) {
         this(at, sound, pitch, volume, 1);
      }
   }

   private static final class TimedSound extends AbstractTickableSoundInstance {
      private final long startedAt;
      private final float gain;
      private final int fadeAt;

      TimedSound(final DropSceneSound.Cue cue, long since, int end) {
         super(cue.sound().get(), SoundSource.UI, new SingleThreadedRandomSource(0L) {
            public int nextInt(int bound) {
               return Math.min(cue.variant(), bound) - 1;
            }
         });
         this.relative = true;
         this.attenuation = Attenuation.NONE;
         this.pitch = cue.pitch();
         this.gain = cue.volume();
         this.fadeAt = end - 30;
         this.startedAt = System.currentTimeMillis() - since;
         this.tick();
      }

      public float getVolume() {
         return this.volume;
      }

      public void tick() {
         long elapsed = System.currentTimeMillis() - this.startedAt;
         this.volume = this.gain * Math.clamp((float)(this.fadeAt - elapsed) / 620.0F, 0.0F, 1.0F);
         if (elapsed >= this.fadeAt) {
            this.stop();
         }
      }
   }
}
