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

	/** One ding with the current settings (also the preview in the menu). */
	public static void ding() {
		Config c = Config.get();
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
