package dev.zenith.feature.scene;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import java.util.List;
import java.util.function.Supplier;

/**
 * Each drop scene's sound, laid on its beats: a build-up while the scene gathers, then a hit
 * when the item lands. Fear asked for a different sound per scene, matched to the animation
 * ("like an end zoom" into the handle landing). All vanilla sounds, played as UI sounds so
 * they are the same loudness wherever you stand.
 *
 * Cues are looked up through suppliers, not stored as sounds: naming SoundEvents when this
 * class loads would touch the sound registry, and the plain unit checks load the drop classes
 * without a game.
 */
final class DropSceneSound {
    private DropSceneSound() { }

    private record Cue(int at, Supplier<SoundEvent> sound, float pitch, float volume) { }

    private static List<Cue> cues(DropScene.Kind kind) {
        return switch (kind) {
            // Necron's seal: the Warden's charge rises as the rings close, the rings lock with a
            // beacon click, and the landing is a sonic boom with an anvil under it.
            case NECRON -> List.of(
                    new Cue(0, () -> SoundEvents.WARDEN_SONIC_CHARGE, 1.15f, .7f),
                    new Cue(180, () -> SoundEvents.BEACON_POWER_SELECT, .6f, .6f),
                    new Cue(950, () -> SoundEvents.RESPAWN_ANCHOR_CHARGE, .8f, .7f),
                    new Cue(1_250, () -> SoundEvents.WARDEN_SONIC_BOOM, 1.1f, .55f),
                    new Cue(1_250, () -> SoundEvents.ANVIL_LAND, .5f, .45f),
                    new Cue(1_330, () -> SoundEvents.WITHER_SHOOT, .7f, .35f));
            // Phoenix: a fire charge catches, the ring roars round, a rush builds, and the
            // landing is the totem's own sound with a blaze burst.
            case PHOENIX -> List.of(
                    new Cue(0, () -> SoundEvents.FIRECHARGE_USE, .8f, .6f),
                    new Cue(500, () -> SoundEvents.BLAZE_BURN, .9f, .7f),
                    new Cue(850, () -> SoundEvents.TRIDENT_RIPTIDE_3.value(), 1.3f, .5f),
                    new Cue(1_300, () -> SoundEvents.TOTEM_USE, 1.15f, .6f),
                    new Cue(1_300, () -> SoundEvents.BLAZE_SHOOT, .8f, .5f),
                    new Cue(1_600, () -> SoundEvents.FIRE_AMBIENT, 1.1f, .8f));
            // Golden Egg: a chime as it lands, a crack with every wobble, rising, then it shatters
            // into a level-up and a bright chime.
            case EGG -> List.of(
                    new Cue(250, () -> SoundEvents.AMETHYST_BLOCK_CHIME, 1.0f, 1f),
                    new Cue(950, () -> SoundEvents.TURTLE_EGG_CRACK, 1.0f, .7f),
                    new Cue(1_150, () -> SoundEvents.TURTLE_EGG_CRACK, 1.15f, .8f),
                    new Cue(1_300, () -> SoundEvents.TURTLE_EGG_CRACK, 1.3f, .9f),
                    new Cue(1_420, () -> SoundEvents.TURTLE_EGG_CRACK, 1.45f, 1f),
                    new Cue(1_500, () -> SoundEvents.AMETHYST_CLUSTER_BREAK, 1.2f, 1f),
                    new Cue(1_500, () -> SoundEvents.PLAYER_LEVELUP, 1.4f, .55f),
                    new Cue(1_560, () -> SoundEvents.NOTE_BLOCK_CHIME.value(), 1.5f, .7f));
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

    /** Play every cue that falls between the last frame and this one. */
    static void play(DropScene.Kind kind, long from, long to) {
        if (to <= from) return;
        var sounds = Minecraft.getInstance().getSoundManager();
        for (Cue c : cues(kind)) {
            if (c.at() > from && c.at() <= to)
                sounds.play(SimpleSoundInstance.forUI(c.sound().get(), c.pitch(), c.volume()));
        }
    }
}
