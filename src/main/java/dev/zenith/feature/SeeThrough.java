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
		dev.zenith.core.Say.say(c.seeThrough ? "§7See-through window §aon§7 (" + c.seeThroughOpacity + "%)." : "§7See-through window §coff§7.");
	}

	private static long lastSet;

	/** Sets the opacity again soon (after the window changed, like going borderless). */
	public static void reapply() {
		applied = -1f;
	}

	/**
	 * A bolder crosshair while the window is see-through: white bars with a dark edge, drawn over the game's own thin
	 * one. The whole window fades together, so this can't be more solid than the window, but a thick high-contrast cross
	 * stays easy to spot when everything behind it shows through.
	 */
	public static void crosshair(net.minecraft.client.gui.GuiGraphicsExtractor g) {
		Config c = Config.get();
		Minecraft mc = Minecraft.getInstance();
		if (!c.seeThrough || !c.seeThroughCrosshair || mc.player == null || mc.options.hideGui || mc.screen != null
				|| !mc.options.getCameraType().isFirstPerson() || ThirdPersonCrosshair.replaces()) return;
		int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2, arm = 6, edge = 0xFF000000, fill = 0xFFFFFFFF;
		// Dark outline first, then the white cross inside it.
		g.fill(cx - arm - 1, cy - 2, cx + arm + 2, cy + 3, edge);
		g.fill(cx - 2, cy - arm - 1, cx + 3, cy + arm + 2, edge);
		g.fill(cx - arm, cy - 1, cx + arm + 1, cy + 2, fill);
		g.fill(cx - 1, cy - arm, cx + 2, cy + arm + 1, fill);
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
