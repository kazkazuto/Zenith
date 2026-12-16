package dev.zenith.ui;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Two blurs in one frame, for the frosted glass menu: the frost behind the panel, and the background blur everywhere
 * else. The game blurs the whole screen at one strength, so it is run twice and the two results are pieced together.
 */
public final class MenuBlur {
	private static boolean wanted, running;
	private static int px, py, pw, ph, corner, frost, back;
	/** A second frosted panel (the cape preview tab), when there is one. */
	private static boolean second;
	private static int sx, sy, sw, sh, scorner;

	/** What the game last told its shaders, so only the blur strength has to change. */
	private static int screenW, screenH;
	private static double glint;
	private static long time;
	private static DeltaTracker delta;
	private static Vec3 camera;
	private static boolean rgss;

	private static GpuTexture before, frosted;

	private MenuBlur() {
	}

	/** Asked each frame the frosted menu is drawn: the panel, in GUI units, and the two strengths. */
	static void request(int x, int y, int w, int h, int radius, int frostStrength, int backStrength) {
		wanted = true;
		second = false;
		px = x;
		py = y;
		pw = w;
		ph = h;
		corner = radius;
		frost = frostStrength;
		back = backStrength;
	}

	/** Called right after {@link #request}: one more panel beside the first, frosted the same way. */
	static void requestSecond(int x, int y, int w, int h, int radius) {
		second = w > 0 && h > 0;
		sx = x;
		sy = y;
		sw = w;
		sh = h;
		scorner = radius;
	}

	public static void remember(int w, int h, double glintStrength, long gameTime, DeltaTracker tracker, Vec3 eye, boolean filtering) {
		if (running) return;
		screenW = w;
		screenH = h;
		glint = glintStrength;
		time = gameTime;
		delta = tracker;
		camera = eye;
		rgss = filtering;
	}

	/** Does the frame's blur if the frosted menu asked; false to leave the game to blur as usual. */
	public static boolean run(GameRenderer renderer) {
		if (!wanted || running || delta == null) return false;
		wanted = false;
		Minecraft mc = Minecraft.getInstance();
		RenderTarget main = mc.getMainRenderTarget();
		GpuTexture color = main.getColorTexture();
		int w = color.getWidth(0), h = color.getHeight(0);
		if (before == null || before.getWidth(0) != w || before.getHeight(0) != h) {
			if (before != null) {
				before.close();
				frosted.close();
			}
			int usage = GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC;
			before = RenderSystem.getDevice().createTexture("Zenith menu before blur", usage, color.getFormat(), w, h, 1, 1);
			frosted = RenderSystem.getDevice().createTexture("Zenith menu frost", usage, color.getFormat(), w, h, 1, 1);
		}
		running = true;
		try {
			copy(color, before, 0, 0, w, h);
			strength(renderer, frost);
			renderer.processBlurEffect();
			copy(color, frosted, 0, 0, w, h);
			copy(before, color, 0, 0, w, h);
			if (back > 0) {
				strength(renderer, back);
				renderer.processBlurEffect();
			}
			panel(color, mc.getWindow().getGuiScale(), w, h, px, py, pw, ph, corner);
			if (second) panel(color, mc.getWindow().getGuiScale(), w, h, sx, sy, sw, sh, Math.min(scorner, sw / 2));
		} finally {
			strength(renderer, frost);
			running = false;
		}
		return true;
	}

	/** Puts the frosted picture back inside the panel's rounded shape. The texture's rows count from the bottom. */
	private static void panel(GpuTexture color, int scale, int w, int h, int left, int top, int boxW, int boxH, int radius) {
		int x = left * scale, y = h - (top + boxH) * scale, width = boxW * scale, height = boxH * scale, r = radius * scale;
		for (int row = 0; row < r; row++) {
			double up = r - row - 0.5;
			int inset = (int) Math.round(r - Math.sqrt(r * r - up * up));
			copy(frosted, color, x + inset, y + row, width - inset * 2, 1);
			copy(frosted, color, x + inset, y + height - 1 - row, width - inset * 2, 1);
		}
		copy(frosted, color, x, y + r, width, height - r * 2);
	}

	private static int readFrame, drawFrame;

	/**
	 * Copies the same rectangle from one picture to the other, cut to what is on screen. Done directly: the game's own
	 * texture copy takes a width and height as the far corner, so it lands wrong anywhere but the bottom-left.
	 */
	private static void copy(GpuTexture from, GpuTexture to, int x, int y, int w, int h) {
		int x0 = Math.max(0, x), y0 = Math.max(0, y);
		int x1 = Math.min(from.getWidth(0), x + w), y1 = Math.min(from.getHeight(0), y + h);
		if (x1 <= x0 || y1 <= y0 || !(from instanceof GlTexture source) || !(to instanceof GlTexture target)) return;
		if (readFrame == 0) {
			readFrame = GlStateManager.glGenFramebuffers();
			drawFrame = GlStateManager.glGenFramebuffers();
		}
		int oldRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING), oldDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
		GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFrame);
		GlStateManager._glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, source.glId(), 0);
		GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFrame);
		GlStateManager._glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, target.glId(), 0);
		GlStateManager._disableScissorTest();
		GlStateManager._glBlitFrameBuffer(x0, y0, x1, y1, x0, y0, x1, y1, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
		GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, oldRead);
		GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, oldDraw);
	}

	private static void strength(GameRenderer renderer, int radius) {
		renderer.getGlobalSettingsUniform().update(screenW, screenH, glint, time, delta, radius, camera, rgss);
	}
}
