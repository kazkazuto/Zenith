package dev.zenith.feature;

import dev.zenith.Config;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/** Fades the whole Minecraft window (the desktop shows through) so something behind it can be watched while you play. */
public final class SeeThrough {
	private static float applied = 1f;

	private SeeThrough() {
	}

	public static void toggle() {
		Config c = Config.get();
		c.seeThrough = !c.seeThrough;
		Config.save();
		PlayerEsp.say(c.seeThrough ? "§7See-through window §aon§7 (" + c.seeThroughOpacity + "%)." : "§7See-through window §coff§7.");
	}

	private static long lastSet;

	/** Sets the opacity again soon (after the window changed, like going borderless). */
	public static void reapply() {
		applied = -1f;
	}

	public static void tick(Minecraft mc) {
		if (mc.getWindow() == null) return;
		Config c = Config.get();
		float want = c.seeThrough ? c.seeThroughOpacity / 100f : 1f;
		long now = net.minecraft.util.Util.getMillis();
		// Some window changes quietly reset it, so a faded window is set again every couple of seconds.
		if (want < 1f && now - lastSet > 2000) applied = -1f;
		if (Math.abs(want - applied) < 0.005f) return;
		lastSet = now;
		applied = want;
		try {
			GLFW.glfwSetWindowOpacity(mc.getWindow().handle(), want);
		} catch (Throwable ignored) {
			// not supported on this system (needs a compositing window manager)
		}
	}
}
