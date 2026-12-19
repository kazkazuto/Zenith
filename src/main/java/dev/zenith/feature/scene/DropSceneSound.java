package dev.zenith.feature.scene;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.levelgen.SingleThreadedRandomSource;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Each drop scene's sound, laid on its beats: a build-up while the scene gathers, then a hit
 * when the item lands. Fear asked for a different sound per scene, matched to the animation
 * ("like an end zoom" into the handle landing). Played as UI sounds so
 * they are the same loudness wherever you stand.
 *
 * Cues are looked up through suppliers, not stored as sounds: naming SoundEvents when this
 * class loads would touch the sound registry, and the plain unit checks load the drop classes
 * without a game.
 */
final class DropSceneSound {
    private DropSceneSound() { }

    private record Cue(int at, Supplier<SoundEvent> sound, float pitch, float volume, int variant) {
        Cue(int at, Supplier<SoundEvent> sound, float pitch, float volume) {
            this(at, sound, pitch, volume, 1);
        }
    }

    // V2 uses the same vanilla sample on every play. Variant numbers follow sounds.json, starting at 1.
    // The beacon and heartbeat have leading silence, so they start just before the ring lands.
    private static final List<Cue> NECRON = List.of(
            new Cue(0, () -> SoundEvents.BEACON_ACTIVATE, 1.25f, .44f),
            new Cue(120, () -> SoundEvents.WARDEN_HEARTBEAT, .85f, .87f),
            new Cue(320, () -> SoundEvents.SLIME_SQUISH_SMALL, .78f, .32f, 2),
            new Cue(730, () -> SoundEvents.BEACON_POWER_SELECT, .75f, .64f),
            new Cue(760, () -> SoundEvents.WARDEN_HEARTBEAT, 1f, .83f, 2),
            new Cue(1_030, () -> SoundEvents.SLIME_SQUISH_SMALL, 1.1f, .38f, 4),
            new Cue(1_360, () -> SoundEvents.BEACON_POWER_SELECT, 1f, .68f),
            new Cue(1_360, () -> SoundEvents.WARDEN_HEARTBEAT, 1.18f, .86f, 3),
            new Cue(1_480, () -> SoundEvents.WARDEN_SONIC_CHARGE, 1.18f, .58f),
            new Cue(1_910, () -> SoundEvents.BEACON_POWER_SELECT, 1.5f, .74f),
            new Cue(1_920, () -> SoundEvents.WARDEN_HEARTBEAT, 1.35f, .86f, 4),
            new Cue(2_320, () -> SoundEvents.VAULT_OPEN_SHUTTER, .8f, .84f),
            new Cue(2_320, () -> SoundEvents.RESPAWN_ANCHOR_SET_SPAWN, 1.28f, .57f),
            new Cue(2_600, () -> SoundEvents.ENDER_EYE_LAUNCH, 1.6f, .65f),
            new Cue(3_000, () -> SoundEvents.WARDEN_SONIC_BOOM, 1.05f, .83f),
            new Cue(3_000, () -> SoundEvents.SLIME_SQUISH, .76f, .55f, 3),
            new Cue(3_090, () -> SoundEvents.PLAYER_LEVELUP, 1.06f, .62f),
            new Cue(3_460, () -> SoundEvents.AMETHYST_BLOCK_CHIME, 1.32f, .72f),
            new Cue(3_940, () -> SoundEvents.EXPERIENCE_ORB_PICKUP, 1.5f, .46f),
            new Cue(4_310, () -> SoundEvents.AMETHYST_BLOCK_CHIME, 1.67f, .53f));

    private static final List<Cue> EGG = List.of(
            new Cue(0, () -> SoundEvents.BEACON_ACTIVATE, 0.86f, 0.50f, 1),
            new Cue(265, () -> SoundEvents.WARDEN_HEARTBEAT, 0.85f, 0.74f, 1),
            new Cue(340, () -> SoundEvents.AMETHYST_BLOCK_RESONATE, 0.75f, 0.72f, 1),
            new Cue(530, () -> SoundEvents.ENDER_EYE_LAUNCH, 0.92f, 0.38f, 1),
            new Cue(1020, () -> SoundEvents.WARDEN_HEARTBEAT, 1.0f, 0.73f, 2),
            new Cue(1090, () -> SoundEvents.BEACON_POWER_SELECT, 0.75f, 0.62f, 1),
            new Cue(1090, () -> SoundEvents.AMETHYST_BLOCK_CHIME, 0.75f, 0.36f, 1),
            new Cue(1600, () -> SoundEvents.WARDEN_HEARTBEAT, 1.15f, 0.78f, 3),
            new Cue(1670, () -> SoundEvents.BEACON_POWER_SELECT, 1.00f, 0.64f, 1),
            new Cue(1670, () -> SoundEvents.AMETHYST_BLOCK_CHIME, 1.00f, 0.44f, 1),
            new Cue(1750, () -> SoundEvents.WARDEN_SONIC_CHARGE, 1.18f, 0.51f, 1),
            new Cue(2180, () -> SoundEvents.WARDEN_HEARTBEAT, 1.33f, 0.82f, 4),
            new Cue(2250, () -> SoundEvents.BEACON_POWER_SELECT, 1.50f, 0.70f, 1),
            new Cue(2250, () -> SoundEvents.AMETHYST_BLOCK_CHIME, 1.50f, 0.46f, 1),
            new Cue(2410, () -> SoundEvents.VAULT_OPEN_SHUTTER, 0.94f, 0.84f, 1),
            new Cue(2410, () -> SoundEvents.RESPAWN_ANCHOR_SET_SPAWN, 1.19f, 0.61f, 1),
            new Cue(2670, () -> SoundEvents.ENDER_EYE_LAUNCH, 1.38f, 0.64f, 1),
            new Cue(3060, () -> SoundEvents.AMETHYST_BLOCK_RESONATE, 1.50f, 0.51f, 1),
            new Cue(3240, () -> SoundEvents.WARDEN_SONIC_BOOM, 0.97f, 0.76f, 1),
            new Cue(3240, () -> SoundEvents.END_PORTAL_SPAWN, 1.69f, 0.28f, 1),
            new Cue(3320, () -> SoundEvents.PLAYER_LEVELUP, 1.03f, 0.58f, 1),
            new Cue(3580, () -> SoundEvents.AMETHYST_BLOCK_CHIME, 1.0f, 0.58f, 1),
            new Cue(3870, () -> SoundEvents.EXPERIENCE_ORB_PICKUP, 1.25f, 0.35f, 1),
            new Cue(4200, () -> SoundEvents.AMETHYST_BLOCK_RESONATE, 1.5f, 0.86f, 1),
            new Cue(4200, () -> SoundEvents.EXPERIENCE_ORB_PICKUP, 1.50f, 0.51f, 1),
            new Cue(4600, () -> SoundEvents.AMETHYST_BLOCK_CHIME, 1.50f, 0.51f, 1),
            new Cue(5070, () -> SoundEvents.AMETHYST_BLOCK_CHIME, 2.0f, 0.28f, 1));

    private static List<Cue> cues(DropScene.Kind kind) {
        return switch (kind) {
            case NECRON -> NECRON;
            case EGG -> EGG;
            case PHOENIX -> List.of();
            // Void Core: a portal's hum swells while everything is pulled in, an eye launches,
            // and the core opens with the end portal's boom, softened.
            case VOID -> List.of(
                    new Cue(0, () -> SoundEvents.PORTAL_TRIGGER, 1.4f, .35f),
                    new Cue(950, () -> SoundEvents.ENDER_EYE_LAUNCH, .7f, .8f),
                    new Cue(1_200, () -> SoundEvents.END_PORTAL_SPAWN, 1.25f, .3f),
                    new Cue(1_200, () -> SoundEvents.ENDERMAN_TELEPORT, .6f, .6f),
                    new Cue(1_320, () -> SoundEvents.BEACON_ACTIVATE, 1.3f, .6f));
            // Warden Heart (the Atoned Horror's): a zombie's groan, a heartbeat on each beat, a TNT fuse hissing, then
            // the blast when the heart lands, and it keeps beating.
            case HEART -> List.of(
                    new Cue(0, () -> SoundEvents.ZOMBIE_AMBIENT, .55f, .8f),
                    new Cue(320, () -> SoundEvents.WARDEN_HEARTBEAT, 1.0f, 1f),
                    new Cue(700, () -> SoundEvents.TNT_PRIMED, .9f, .7f),
                    new Cue(820, () -> SoundEvents.WARDEN_HEARTBEAT, 1.1f, 1f),
                    new Cue(1_200, () -> SoundEvents.GENERIC_EXPLODE.value(), .8f, .55f),
                    new Cue(1_200, () -> SoundEvents.PLAYER_LEVELUP, 1.2f, .4f),
                    new Cue(2_100, () -> SoundEvents.WARDEN_HEARTBEAT, 1.0f, .9f),
                    new Cue(3_000, () -> SoundEvents.WARDEN_HEARTBEAT, 1.0f, .8f));
            // Judgement Core: endermen staring, a portal's hum, a scream as they vanish, then the core teleports in.
            case JUDGEMENT -> List.of(
                    new Cue(0, () -> SoundEvents.PORTAL_AMBIENT, 1.3f, .4f),
                    new Cue(250, () -> SoundEvents.ENDERMAN_STARE, 1.0f, .55f),
                    new Cue(1_050, () -> SoundEvents.ENDERMAN_SCREAM, 1.2f, .4f),
                    new Cue(1_250, () -> SoundEvents.ENDERMAN_TELEPORT, .8f, .9f),
                    new Cue(1_250, () -> SoundEvents.BEACON_ACTIVATE, 1.4f, .5f),
                    new Cue(1_330, () -> SoundEvents.AMETHYST_BLOCK_CHIME, .8f, .8f));
            // Frozen Core: a chime for each piece landing, rising, ice creeping in and cracking, then it shatters.
            case FROZEN -> List.of(
                    new Cue(0, () -> SoundEvents.BEACON_ACTIVATE, 1.5f, .5f),
                    new Cue(560, () -> SoundEvents.AMETHYST_BLOCK_CHIME, .8f, 1f),
                    new Cue(960, () -> SoundEvents.AMETHYST_BLOCK_CHIME, 1.0f, 1f),
                    new Cue(1_330, () -> SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f, 1f),
                    new Cue(1_640, () -> SoundEvents.AMETHYST_BLOCK_CHIME, 1.4f, 1f),
                    new Cue(1_950, () -> SoundEvents.POWDER_SNOW_PLACE, .8f, 1f),
                    new Cue(2_380, () -> SoundEvents.TURTLE_EGG_CRACK, .6f, .9f),
                    new Cue(2_650, () -> SoundEvents.TURTLE_EGG_CRACK, .8f, 1f),
                    new Cue(2_960, () -> SoundEvents.GLASS_BREAK, .7f, 1f),
                    new Cue(2_960, () -> SoundEvents.PLAYER_HURT_FREEZE, .9f, .6f),
                    new Cue(3_050, () -> SoundEvents.END_PORTAL_SPAWN, 1.8f, .25f),
                    new Cue(3_200, () -> SoundEvents.AMETHYST_CLUSTER_BREAK, 1.3f, 1f));
            // Warden Core: a shriek for each warning level, the sculk giving way, a sonic charge and the boom.
            case WARDEN -> List.of(
                    new Cue(330, () -> SoundEvents.SCULK_SHRIEKER_SHRIEK, .8f, .45f),
                    new Cue(330, () -> SoundEvents.WARDEN_HEARTBEAT, 1.0f, 1f),
                    new Cue(1_130, () -> SoundEvents.SCULK_SHRIEKER_SHRIEK, .95f, .5f),
                    new Cue(1_730, () -> SoundEvents.SCULK_SHRIEKER_SHRIEK, 1.1f, .55f),
                    new Cue(2_180, () -> SoundEvents.SCULK_SHRIEKER_SHRIEK, 1.3f, .65f),
                    new Cue(2_180, () -> SoundEvents.WARDEN_SONIC_CHARGE, 1.3f, .6f),
                    new Cue(2_750, () -> SoundEvents.SCULK_BLOCK_SPREAD, .7f, 1f),
                    new Cue(3_430, () -> SoundEvents.WARDEN_SONIC_BOOM, 1.0f, .65f),
                    new Cue(3_430, () -> SoundEvents.SCULK_SHRIEKER_BREAK, .8f, 1f),
                    new Cue(3_800, () -> SoundEvents.BEACON_ACTIVATE, 1.2f, .6f));
        };
    }

    /** UI playback with fixed variants and a fade over the last 620 ms of audio. */
    private static final class TimedSound extends AbstractTickableSoundInstance {
        private final long startedAt;
        private final float gain;
        private final int fadeAt;

        TimedSound(Cue cue, long since, int end) {
            // Vanilla chooses among equally weighted variants with nextInt(totalWeight).
            // Keep the choice in range if a resource pack supplies fewer variants.
            super(cue.sound().get(), SoundSource.UI, new SingleThreadedRandomSource(0) {
                @Override public int nextInt(int bound) {
                    return Math.min(cue.variant(), bound) - 1;
                }
            });
            relative = true;
            attenuation = Attenuation.NONE;
            pitch = cue.pitch();
            gain = cue.volume();
            fadeAt = end - 30;
            startedAt = System.currentTimeMillis() - since;
            tick();
        }

        // V2 mixed the files at the cue gains. Vanilla would multiply the chimes by another 0.2.
        @Override public float getVolume() { return volume; }

        @Override public void tick() {
            long elapsed = System.currentTimeMillis() - startedAt;
            volume = gain * Math.clamp((fadeAt - elapsed) / 620f, 0f, 1f);
            if (elapsed >= fadeAt) stop();
        }
    }

    private static final List<TimedSound> timedSounds = new ArrayList<>();
    private static SimpleSoundInstance sceneTrack;

    static void stopTrack() {
        if (!timedSounds.isEmpty()) {
            var sounds = Minecraft.getInstance().getSoundManager();
            for (TimedSound sound : timedSounds) sounds.stop(sound);
            timedSounds.clear();
        }
        if (sceneTrack != null) {
            Minecraft.getInstance().getSoundManager().stop(sceneTrack);
            sceneTrack = null;
        }
    }

    /** Play every cue that falls between the last frame and this one. */
    static void play(DropScene.Kind kind, long from, long to) {
        if (to <= from) return;
        var sounds = Minecraft.getInstance().getSoundManager();
        if (kind == DropScene.Kind.PHOENIX) {
            if (from < 0 && to < PhoenixDropEffect.DURATION * 1000) {
                var id = net.minecraft.resources.Identifier.fromNamespaceAndPath("zenith", "phoenix_drop");
                sceneTrack = SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(id), 1f, 1f);
                sounds.play(sceneTrack);
            }
            return;
        }
        for (Cue c : cues(kind)) {
            if (c.at() <= from || c.at() > to) continue;
            if (kind == DropScene.Kind.NECRON || kind == DropScene.Kind.EGG) {
                TimedSound sound = new TimedSound(c, to, kind == DropScene.Kind.EGG ? GoldenEggScene.LENGTH : NecronScene.LENGTH);
                timedSounds.add(sound);
                sounds.play(sound);
            } else {
                sounds.play(SimpleSoundInstance.forUI(c.sound().get(), c.pitch(), c.volume()));
            }
        }
    }
}
