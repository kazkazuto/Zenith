package dev.zenith.feature;

import dev.zenith.Config;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

/**
 * Dopamine mode, a joke feature from the old 1.8.9 clients: a bright ding on every click or swing, like a stream of
 * experience orbs. Plays on a mouse press, and also when your arm swings by itself (an auto clicker, held buttons).
 */
public final class Dopamine {
	public static final int SOUNDS = 6;
	private static final String[] NAMES = {"Orb ding", "Level up", "Bell", "Pling", "Click", "Meow"};
	private static boolean leftDown, rightDown;
	private static int lastSwing = -1;

	private Dopamine() {
	}

	public static String name(int i) {
		return NAMES[Math.floorMod(i, NAMES.length)];
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(Dopamine::tick);
		net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(net.minecraft.resources.Identifier.fromNamespaceAndPath(dev.zenith.Zenith.ID, "dopamine_dvd"), (g, d) -> drawDvd(g));
	}

	private static SoundEvent sound() {
		return switch (Config.get().dopamineSound) {
			case 1 -> SoundEvents.PLAYER_LEVELUP;
			case 2 -> SoundEvents.NOTE_BLOCK_BELL.value();
			case 3 -> SoundEvents.NOTE_BLOCK_PLING.value();
			case 4 -> SoundEvents.UI_BUTTON_CLICK.value();
			case 5 -> dev.zenith.core.Meow.SOUND;
			default -> SoundEvents.EXPERIENCE_ORB_PICKUP;
		};
	}

	// ------------------------------------------------------------------ the bouncing DVD-style box

	private static float dvdX = -1, dvdY, dvdDx = 1, dvdDy = 1;
	private static int dvdColor = 0xFF8A00C9;
	private static long dvdLast;
	private static final int[] DVD_COLORS = {0xFF8A00C9, 0xFFB000A0, 0xFF5A00D0, 0xFFC80020, 0xFFE05A00, 0xFF00A0C8, 0xFF20B030, 0xFFD0B000, 0xFF0050E0};

	/** A square saying Dopamine that drifts across the screen and bounces off the edges, changing color on each bounce. */
	private static void drawDvd(net.minecraft.client.gui.GuiGraphicsExtractor g) {
		Config c = Config.get();
		Minecraft mc = Minecraft.getInstance();
		if (!c.dopamine || !c.dopamineDvd || mc.options.hideGui) {
			dvdLast = 0;
			return;
		}
		int w = g.guiWidth(), h = g.guiHeight();
		int size = Math.max(24, Math.round(h * 0.14f));
		long now = net.minecraft.util.Util.getMillis();
		float dt = dvdLast == 0 ? 0 : Math.min(0.1f, (now - dvdLast) / 1000f);
		dvdLast = now;
		if (dvdX < 0) {
			dvdX = (float) Math.random() * (w - size);
			dvdY = (float) Math.random() * (h - size);
		}
		float speed = h * 0.32f * c.dopamineDvdSpeed / 100f;
		dvdX += dvdDx * speed * dt;
		dvdY += dvdDy * speed * dt;
		boolean bounced = false;
		if (dvdX <= 0) { dvdX = 0; dvdDx = 1; bounced = true; }
		if (dvdX >= w - size) { dvdX = w - size; dvdDx = -1; bounced = true; }
		if (dvdY <= 0) { dvdY = 0; dvdDy = 1; bounced = true; }
		if (dvdY >= h - size) { dvdY = h - size; dvdDy = -1; bounced = true; }
		if (bounced) {
			int next;
			do next = DVD_COLORS[(int) (Math.random() * DVD_COLORS.length)]; while (next == dvdColor);
			dvdColor = next;
		}
		int x = Math.round(dvdX), y = Math.round(dvdY);
		dev.zenith.ui.Draw.rect(g, x, y, size, size, dvdColor);
		var font = mc.font;
		String t = "Dopamine";
		var pose = g.pose();
		float sc = Math.max(0.5f, (size - 6) / (float) font.width(t));
		pose.pushMatrix();
		pose.translate(x + size / 2f, y + size / 2f - 4 * sc);
		pose.scale(sc, sc);
		dev.zenith.ui.Draw.text(g, font, t, -font.width(t) / 2, 0, 0xFF1A1A1A);
		pose.popMatrix();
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
		Config c = Config.get();
		if (ours || !c.dopamine || !c.dopamineAllSounds || s == null) return false;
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
		float pitch = Math.clamp(base * (float) Math.pow(2, semis / 12.0) * c.dopaminePitch / 100f, 0.5f, 2f);
		float volume = Math.clamp(vol, 0.2f, 1f) * c.dopamineVolume / 100f;
		replaced++;
		lastPitch = pitch;
		ours = true;
		try {
			if (c.dopamineSound == 5) dev.zenith.core.Meow.play(volume, pitch);
			else Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound(), pitch, Math.min(1f, volume)));
		} finally {
			ours = false;
		}
		return true;
	}

	/** One ding with the current settings (also the preview in the menu). */
	public static void ding() {
		Config c = Config.get();
		ours = true;
		try {
			dingNow(c);
		} finally {
			ours = false;
		}
	}

	private static void dingNow(Config c) {
		if (c.dopamineSound == 5) {
			// Meow dopamine: a meow on every click, at any loudness up to 300%.
			dev.zenith.core.Meow.play(c.dopamineVolume / 100f, c.dopaminePitch / 100f * (0.9f + (float) Math.random() * 0.25f));
			return;
		}
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound(), c.dopaminePitch / 100f, Math.min(1f, c.dopamineVolume / 100f)));
	}

	private static void tick(Minecraft mc) {
		Config c = Config.get();
		if (!c.dopamine || mc.player == null || mc.getWindow() == null || mc.screen != null) {
			leftDown = false;
			rightDown = false;
			lastSwing = -1;
			return;
		}
		long window = mc.getWindow().handle();
		boolean left = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
		boolean right = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
		boolean play = false;
		if (c.dopamineLeft && left && !leftDown) play = true;
		if (c.dopamineRight && right && !rightDown) play = true;
		leftDown = left;
		rightDown = right;
		// An arm swing that starts on its own (nothing pressed this tick): an auto clicker, or a held button repeating.
		int swing = mc.player.swinging ? mc.player.swingTime : -1;
		if (c.dopamineLeft && swing >= 0 && (lastSwing < 0 || swing < lastSwing) && !play) play = true;
		lastSwing = swing;
		if (play) ding();
	}
}
