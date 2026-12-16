package dev.zenith.feature;

import dev.zenith.Config;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import org.lwjgl.PointerBuffer;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWVidMode;

/**
 * A borderless window the size of the screen, instead of true fullscreen. Discord and other capture apps can't always
 * see a true fullscreen Java window, but they can see a borderless one.
 */
public final class Borderless {
	private static boolean applied;
	private static int[] saved; // x, y, width, height before going borderless

	private Borderless() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(Borderless::tick);
	}

	private static void tick(Minecraft mc) {
		if (mc.getWindow() == null) return;
		long window = mc.getWindow().handle();
		boolean want = Config.get().borderless;
		// True fullscreen has a monitor attached; leave that alone.
		if (GLFW.glfwGetWindowMonitor(window) != 0) return;
		if (want && !applied) {
			int[] x = new int[1], y = new int[1], w = new int[1], h = new int[1];
			GLFW.glfwGetWindowPos(window, x, y);
			GLFW.glfwGetWindowSize(window, w, h);
			saved = new int[]{x[0], y[0], w[0], h[0]};
			long monitor = monitorFor(window, x[0] + w[0] / 2, y[0] + h[0] / 2);
			GLFWVidMode mode = monitor == 0 ? null : GLFW.glfwGetVideoMode(monitor);
			if (mode == null) return;
			int[] mx = new int[1], my = new int[1];
			GLFW.glfwGetMonitorPos(monitor, mx, my);
			GLFW.glfwSetWindowAttrib(window, GLFW.GLFW_DECORATED, GLFW.GLFW_FALSE);
			GLFW.glfwSetWindowPos(window, mx[0], my[0]);
			// One pixel taller than the screen: Windows treats a window exactly the screen's size as fullscreen and
			// stops blending it, which breaks the see-through window.
			GLFW.glfwSetWindowSize(window, mode.width(), mode.height() + 1);
			applied = true;
			SeeThrough.reapply();
		} else if (!want && applied) {
			GLFW.glfwSetWindowAttrib(window, GLFW.GLFW_DECORATED, GLFW.GLFW_TRUE);
			if (saved != null) {
				GLFW.glfwSetWindowPos(window, saved[0], saved[1]);
				GLFW.glfwSetWindowSize(window, saved[2], saved[3]);
			}
			applied = false;
			SeeThrough.reapply();
		}
	}

	/** The monitor that holds the given point, or the primary one. */
	private static long monitorFor(long window, int px, int py) {
		PointerBuffer monitors = GLFW.glfwGetMonitors();
		if (monitors != null) {
			for (int i = 0; i < monitors.remaining(); i++) {
				long m = monitors.get(i);
				GLFWVidMode mode = GLFW.glfwGetVideoMode(m);
				if (mode == null) continue;
				int[] mx = new int[1], my = new int[1];
				GLFW.glfwGetMonitorPos(m, mx, my);
				if (px >= mx[0] && px < mx[0] + mode.width() && py >= my[0] && py < my[0] + mode.height()) return m;
			}
		}
		return GLFW.glfwGetPrimaryMonitor();
	}
}
