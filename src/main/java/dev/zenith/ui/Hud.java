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
		Config.get().hudScale.remove(e.id());
	}

	public static final float MIN_SCALE = 0.5f, MAX_SCALE = 3f;

	/** An element's size: 1 is normal. */
	public static float scale(Element e) {
		Float s = Config.get().hudScale.get(e.id());
		return s == null ? 1f : Math.clamp(s, MIN_SCALE, MAX_SCALE);
	}

	/** Makes an element bigger (positive steps) or smaller, a tenth at a time. */
	public static void resize(Element e, int steps) {
		float next = Math.round((scale(e) + steps * 0.1f) * 10) / 10f;
		next = Math.clamp(next, MIN_SCALE, MAX_SCALE);
		if (Math.abs(next - 1f) < 0.001f) Config.get().hudScale.remove(e.id());
		else Config.get().hudScale.put(e.id(), next);
	}

	/** Where an element sits on screen at its size: {x, y, w, h}, or null when it has nothing to show. */
	public static int[] box(Element e, boolean sample, int screenW, int screenH) {
		int[] s = e.size(sample);
		if (s == null) return null;
		float sc = scale(e);
		int w = Math.round(s[0] * sc), h = Math.round(s[1] * sc);
		int[] at = place(e, w, h, screenW, screenH);
		return new int[]{at[0], at[1], w, h};
	}

	/** Draws an element at its place and size; returns its box, or null when there was nothing to draw. */
	public static int[] draw(GuiGraphicsExtractor g, Element e, boolean sample) {
		int[] b = box(e, sample, g.guiWidth(), g.guiHeight());
		if (b == null) return null;
		float sc = scale(e);
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(b[0], b[1]);
		pose.scale(sc, sc);
		e.draw(g, 0, 0, sample);
		pose.popMatrix();
		return b;
	}

	/** Draws every element that has something to show, where it's been put, at its size. */
	public static void drawAll(GuiGraphicsExtractor g) {
		for (Element e : ELEMENTS) draw(g, e, false);
	}
}
