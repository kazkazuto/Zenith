package dev.zenith.ui;

import dev.zenith.Config;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/**
 * The movable HUD elements and where each sits. A position is kept as fractions of the screen so it stays in the
 * same place at any window size or GUI scale; the HUD editor drags them.
 */
public final class Hud {
	/** One movable element: drawn at (x, y), with a sample to show in the editor when it has nothing to show. */
	public interface Element {
		String id();

		String name();

		float defaultX();

		float defaultY();

		/** Whether it should be shown in the editor at all (the vanish status only for staff). */
		default boolean available() {
			return true;
		}

		/** Its size {w, h}, or null when there's nothing to draw. */
		int[] size(boolean sample);

		void draw(GuiGraphicsExtractor g, int x, int y, boolean sample);
	}

	private static final List<Element> ELEMENTS = new ArrayList<>();

	private Hud() {
	}

	public static void register(Element e) {
		ELEMENTS.add(e);
	}

	public static List<Element> elements() {
		return ELEMENTS;
	}

	/** Where an element of this size goes on a screen of this size, kept fully on screen. */
	public static int[] place(Element e, int w, int h, int screenW, int screenH) {
		float[] f = Config.get().hud.get(e.id());
		float fx = f == null || f.length < 2 ? e.defaultX() : f[0], fy = f == null || f.length < 2 ? e.defaultY() : f[1];
		int x = Math.round(fx * screenW), y = Math.round(fy * screenH);
		return new int[]{Math.clamp(x, 0, Math.max(0, screenW - w)), Math.clamp(y, 0, Math.max(0, screenH - h))};
	}

	public static void move(Element e, int x, int y, int screenW, int screenH) {
		Config.get().hud.put(e.id(), new float[]{x / (float) Math.max(1, screenW), y / (float) Math.max(1, screenH)});
	}

	public static void reset(Element e) {
		Config.get().hud.remove(e.id());
	}

	/** Draws every element that has something to show, where it's been put. */
	public static void drawAll(GuiGraphicsExtractor g) {
		for (Element e : ELEMENTS) {
			int[] s = e.size(false);
			if (s == null) continue;
			int[] at = place(e, s[0], s[1], g.guiWidth(), g.guiHeight());
			e.draw(g, at[0], at[1], false);
		}
	}
}
