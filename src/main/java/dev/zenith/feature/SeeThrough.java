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

	public static void tick(Minecraft mc) {
		if (mc.getWindow() == null) return;
		Config c = Config.get();
		float want = c.seeThrough ? c.seeThroughOpacity / 100f : 1f;
		if (Math.abs(want - applied) < 0.005f) return;
		applied = want;
		try {
			GLFW.glfwSetWindowOpacity(mc.getWindow().handle(), want);
		} catch (Throwable ignored) {
			// not supported on this system (needs a compositing window manager)
		}
	}
}
