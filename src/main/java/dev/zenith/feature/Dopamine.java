package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.core.Meow;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

import java.util.concurrent.ThreadLocalRandom;

/** Clicks, swings and optional game sound replacements. All effects are local. */
public final class Dopamine {
	// Keep saved sound indices stable. Shuffle is the extra choice after the individual sounds.
	private record Tone(String label, SoundEvent event) {}
	private static final SoundEvent IMPACT = SoundEvent.createVariableRangeEvent(
			net.minecraft.resources.Identifier.fromNamespaceAndPath(dev.zenith.Zenith.ID, "dopamine_impact"));
	private static final Tone[] TONES = {
			new Tone("Orb ding", SoundEvents.EXPERIENCE_ORB_PICKUP),
			new Tone("Level up", SoundEvents.PLAYER_LEVELUP),
			new Tone("Bell", SoundEvents.NOTE_BLOCK_BELL.value()),
			new Tone("Pling", SoundEvents.NOTE_BLOCK_PLING.value()),
			new Tone("Click", SoundEvents.UI_BUTTON_CLICK.value()),
			new Tone("Meow", Meow.SOUND),
			new Tone("Kick", SoundEvents.NOTE_BLOCK_BASEDRUM.value()),
			new Tone("Bass", SoundEvents.NOTE_BLOCK_BASS.value()),
			new Tone("Mace slam", SoundEvents.MACE_SMASH_GROUND_HEAVY),
			new Tone("8-bit", SoundEvents.NOTE_BLOCK_BIT.value()),
			new Tone("Amethyst", SoundEvents.AMETHYST_BLOCK_CHIME),
			new Tone("Bubble pop", SoundEvents.BUBBLE_COLUMN_BUBBLE_POP),
			new Tone("Hit marker", SoundEvents.ARROW_HIT_PLAYER),
			new Tone("Chime", SoundEvents.NOTE_BLOCK_CHIME.value()),
			new Tone("Pickup", SoundEvents.ITEM_PICKUP),
			new Tone("Cowbell", SoundEvents.NOTE_BLOCK_COW_BELL.value()),
			new Tone("Banjo", SoundEvents.NOTE_BLOCK_BANJO.value()),
			new Tone("Xylophone", SoundEvents.NOTE_BLOCK_XYLOPHONE.value()),
			new Tone("Slime", SoundEvents.SLIME_BLOCK_HIT),
			new Tone("Snare", SoundEvents.NOTE_BLOCK_SNARE.value()),
			new Tone("Hi-hat", SoundEvents.NOTE_BLOCK_HAT.value()),
			new Tone("Trident", SoundEvents.TRIDENT_HIT),
			new Tone("Twinkle", SoundEvents.FIREWORK_ROCKET_TWINKLE),
			new Tone("Didgeridoo", SoundEvents.NOTE_BLOCK_DIDGERIDOO.value()),
			new Tone("Sub impact", IMPACT)
	};
	public static final int SOUNDS = TONES.length + 1;
	private static long nextBass, nextBounce;
	private static int previous = -1;
	private static boolean leftDown, rightDown;
	private static int lastSwing = -1;

	private Dopamine() {
	}

	public static String name(int i) {
		int index = Math.floorMod(i, SOUNDS);
		return index == TONES.length ? "Shuffle" : TONES[index].label();
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(Dopamine::tick);
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> DopamineBass.active(false));
		net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(net.minecraft.resources.Identifier.fromNamespaceAndPath(dev.zenith.Zenith.ID, "dopamine_dvd"), (g, d) -> DopamineBoxes.draw(g));
	}

	/** How many game sounds have been swapped for the ding (for the test). */
	public static int replaced;
	public static float lastPitch;

	/** True while Zenith plays its own replacement, so it isn't replaced again. */
	private static boolean ours;

	/**
	 * Every sound mode: the game is about to play {@code s}; play the dopamine sound in its place instead and return
	 * true. Each sound keeps its own pitch, nudged up or down by which sound it was, so different things ding differently.
	 * Music, records and looping sounds (rain, minecarts) are left alone.
	 */
	public static boolean replace(net.minecraft.client.resources.sounds.SoundInstance s) {
		var c = Config.get().dopamineMix();
		if (ours || !Config.get().dopamine || c.volume <= 0 || !c.allSounds || s == null) return false;
		var src = s.getSource();
		if (src == net.minecraft.sounds.SoundSource.MUSIC || src == net.minecraft.sounds.SoundSource.RECORDS || src == net.minecraft.sounds.SoundSource.AMBIENT || s.isLooping()) return false;
		float base;
		float vol;
		try {
			base = s.getPitch();
			vol = s.getVolume();
		} catch (Exception e) {
			base = 1f;
			vol = 1f;
		}
		int semis = Math.floorMod(s.getIdentifier().toString().hashCode(), 13) - 6;
		float pitch = Math.clamp(base * (float) Math.pow(2, semis / 12.0) * c.pitch / 100f, 0.5f, 2f);
		float volume = Math.clamp(vol, 0.2f, 1f) * c.volume / 100f;
		replaced++;
		lastPitch = pitch;
		play(c, volume, pitch, false);
		return true;
	}

	/** Also used for the sound picker preview. */
	public static void ding() {
		var c = Config.get().dopamineMix();
		play(c, c.volume / 100f, c.pitch / 100f, true);
	}

	static int shuffled(int last) {
		int pick = ThreadLocalRandom.current().nextInt(TONES.length - (last < 0 ? 0 : 1));
		return last >= 0 && pick >= last ? pick + 1 : pick;
	}

	static SoundEvent sound(int index) { return TONES[index].event(); }

	private static void play(Config.DopamineMix c, float volume, float pitch, boolean click) {
		if (volume <= 0) return;
		int index = c.sound;
		if (index == TONES.length) {
			index = previous = shuffled(previous);
			volume = Math.min(1f, volume);
		}
		ours = true;
		try {
			var sounds = Minecraft.getInstance().getSoundManager();
			if (index == 5) Meow.play(volume, click ? pitch * ThreadLocalRandom.current().nextFloat(.9f, 1.15f) : pitch);
			else sounds.play(SimpleSoundInstance.forUI(sound(index), pitch, Math.min(1f, volume)));

			// Share a single low-end layer across clicks, game sounds and simultaneous rebounds.
			float gain = Math.min(1f, volume) / 100f;
			long now = Util.getMillis();
			if ((c.bassMix > 0 || c.kickMix > 0) && now >= nextBass) {
				nextBass = now + 120;
				if (c.kickMix > 0) sounds.play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), .72f, gain * c.kickMix * .65f));
				if (c.bassMix > 0 && sound(index) != IMPACT) sounds.play(SimpleSoundInstance.forUI(IMPACT, 1f, gain * c.bassMix));
			}
		} finally {
			ours = false;
		}
	}

	private static void tick(Minecraft mc) {
		var c = Config.get().dopamineMix();
		DopamineBass.active(mc.player != null && !mc.options.hideGui
				&& (Config.get().dopamine && (c.dvd || c.waves) && c.bass || RgbFilter.syncing()));
		boolean bounced = DopamineBoxes.takeBounce();
		if (!Config.get().dopamine || mc.player == null || mc.getWindow() == null || mc.screen != null) {
			leftDown = false;
			rightDown = false;
			lastSwing = -1;
			return;
		}
		long window = mc.getWindow().handle();
		boolean left = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
		boolean right = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
		boolean play = false;
		if (c.left && left && !leftDown) play = true;
		if (c.right && right && !rightDown) play = true;
		leftDown = left;
		rightDown = right;
		// An arm swing that starts on its own (nothing pressed this tick): an auto clicker, or a held button repeating.
		int swing = mc.player.swinging ? mc.player.swingTime : -1;
		if (c.left && swing >= 0 && (lastSwing < 0 || swing < lastSwing) && !play) play = true;
		lastSwing = swing;
		long now = Util.getMillis();
		if (play) {
			DopamineBoxes.hit(now);
			ding();
		} else if (bounced && !mc.options.hideGui && c.dvd && c.bounceSound
				&& now >= nextBounce) {
			nextBounce = now + c.bounceInterval;
			play(c, Math.min(1f, c.volume / 100f) * c.bounceVolume / 100f, c.pitch / 100f, true);
		}
	}
}
