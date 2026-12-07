package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.core.Meow;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

/**
 * Meowmere mode: dopamine mode with meows. Game sounds turn into meows at their own pitches, and clicks meow. The
 * strength decides how far it goes: low, only a few kinds of sound meow and only now and then; full, every sound meows.
 * A cat photo saying Meow can bounce around the screen like the old DVD logo.
 */
public final class Meowmere {
	private static final Identifier CAT = Identifier.fromNamespaceAndPath(dev.zenith.Zenith.ID, "textures/gui/meow_cat.png");
	private static final Identifier MEI_MEI = Identifier.fromNamespaceAndPath(dev.zenith.Zenith.ID, "textures/gui/meow_meimei.png");
	private static final java.util.Random RANDOM = new java.util.Random();
	private static boolean leftDown, rightDown, ours;

	/** How many game sounds have become meows (for the test). */
	public static int replaced;

	private Meowmere() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(Meowmere::tick);
		net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(dev.zenith.Zenith.ID, "meowmere_dvd"), (g, d) -> drawDvd(g));
	}

	private static float strength() {
		return Math.clamp(Config.get().meowmereStrength, 1, 100) / 100f;
	}

	/**
	 * The game is about to play {@code s}: play a meow instead and return true, or false to let it play. Whether a
	 * kind of sound meows at all is fixed by its name (more kinds as the strength goes up), and then each time it plays
	 * there's a chance it meows (always at full strength). Music, records, ambience and looping sounds are left alone.
	 */
	public static boolean replace(net.minecraft.client.resources.sounds.SoundInstance s) {
		Config c = Config.get();
		if (ours || !c.meowmere || s == null) return false;
		var src = s.getSource();
		if (src == net.minecraft.sounds.SoundSource.MUSIC || src == net.minecraft.sounds.SoundSource.RECORDS || src == net.minecraft.sounds.SoundSource.AMBIENT || s.isLooping()) return false;
		String id = s.getIdentifier().toString();
		if (id.equals("minecraft:entity.cat.ambient")) return false;
		float k = strength();
		int kind = Math.floorMod(id.hashCode() * 31 + 7, 100);
		if (kind >= Math.round(k * 100)) return false;
		if (RANDOM.nextFloat() > 0.25f + 0.75f * k) return false;
		float base, vol;
		try {
			base = s.getPitch();
			vol = s.getVolume();
		} catch (Exception e) {
			base = 1f;
			vol = 1f;
		}
		int semis = Math.floorMod(id.hashCode(), 15) - 7;
		float pitch = Math.clamp(base * (float) Math.pow(2, semis / 12.0) * (0.96f + RANDOM.nextFloat() * 0.08f), 0.5f, 2f);
		replaced++;
		meow(Math.clamp(vol, 0.2f, 1f) * c.meowmereVolume / 100f, pitch);
		return true;
	}

	private static void meow(float volume, float pitch) {
		ours = true;
		try {
			Meow.play(volume, pitch);
		} finally {
			ours = false;
		}
	}

	/** One meow with the current settings (the menu's preview). */
	public static void preview() {
		meow(Config.get().meowmereVolume / 100f, 0.8f + RANDOM.nextFloat() * 0.5f);
	}

	private static void tick(Minecraft mc) {
		Config c = Config.get();
		if (!c.meowmere || mc.player == null || mc.getWindow() == null || mc.screen != null) {
			leftDown = false;
			rightDown = false;
			return;
		}
		long window = mc.getWindow().handle();
		boolean left = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
		boolean right = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
		boolean click = left && !leftDown || right && !rightDown;
		leftDown = left;
		rightDown = right;
		if (click && RANDOM.nextFloat() < 0.2f + 0.8f * strength())
			meow(c.meowmereVolume / 100f, 0.7f + RANDOM.nextFloat() * 0.8f);
	}

	// ------------------------------------------------------------------ the bouncing cat

	private static float dvdX = -1, dvdY, dvdDx = 1, dvdDy = -1;
	private static int dvdColor = 0xFFFF7AC8;
	private static long dvdLast;
	private static final int[] COLORS = {0xFFFF7AC8, 0xFF7AD7FF, 0xFFFFD34D, 0xFF8CFF7A, 0xFFFF8A4D, 0xFFC08CFF, 0xFFFFFFFF, 0xFF4DFFD8};

	/** A cat photo saying Meow that drifts across the screen and bounces off the edges, its frame changing color on each bounce. */
	private static void drawDvd(GuiGraphicsExtractor g) {
		Config c = Config.get();
		Minecraft mc = Minecraft.getInstance();
		if (!c.meowmere || !c.meowmereDvd || mc.options.hideGui) {
			dvdLast = 0;
			return;
		}
		int w = g.guiWidth(), h = g.guiHeight();
		int size = Math.max(28, Math.round(h * 0.16f));
		long now = net.minecraft.util.Util.getMillis();
		float dt = dvdLast == 0 ? 0 : Math.min(0.1f, (now - dvdLast) / 1000f);
		dvdLast = now;
		if (dvdX < 0) {
			dvdX = (float) Math.random() * (w - size);
			dvdY = (float) Math.random() * (h - size);
		}
		float speed = h * 0.32f * c.meowmereDvdSpeed / 100f;
		dvdX += dvdDx * speed * dt;
		dvdY += dvdDy * speed * dt;
		boolean bounced = false;
		if (dvdX <= 0) { dvdX = 0; dvdDx = 1; bounced = true; }
		if (dvdX >= w - size) { dvdX = w - size; dvdDx = -1; bounced = true; }
		if (dvdY <= 0) { dvdY = 0; dvdDy = 1; bounced = true; }
		if (dvdY >= h - size) { dvdY = h - size; dvdDy = -1; bounced = true; }
		if (bounced) {
			int next;
			do next = COLORS[RANDOM.nextInt(COLORS.length)]; while (next == dvdColor);
			dvdColor = next;
		}
		int x = Math.round(dvdX), y = Math.round(dvdY), b = Math.max(2, size / 20);
		dev.zenith.ui.Draw.rect(g, x, y, size, size, dvdColor);
		boolean mei = c.meowmerePicture == 1;
		g.blit(RenderPipelines.GUI_TEXTURED, mei ? MEI_MEI : CAT, x + b, y + b, 0f, 0f, size - 2 * b, size - 2 * b, 128, 128, 128, 128);
		var font = mc.font;
		String t = "Meow";
		float sc = Math.max(0.6f, size * 0.55f / font.width(t));
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x + size / 2f, mei ? y + b + 3 * sc : y + size - b - 10 * sc);
		pose.scale(sc, sc);
		int tx = -font.width(t) / 2;
		dev.zenith.ui.Draw.text(g, font, t, tx + 1, 1, 0xFF000000);
		dev.zenith.ui.Draw.text(g, font, t, tx, 0, dvdColor);
		pose.popMatrix();
	}
}
