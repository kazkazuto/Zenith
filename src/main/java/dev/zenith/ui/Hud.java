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

		/** What its position and scale are saved under; differs from the id where each look has its own layout. */
		default String layoutKey() {
			return id();
		}

		float defaultX();

		float defaultY();

		/** Whether it should be shown in the editor at all (the vanish status only for staff). */
		default boolean available() {
			return true;
		}

		/** Whether its feature is switched on; the editors leave out what isn't, to keep them uncluttered. */
		default boolean switchedOn() {
			return !(this instanceof dev.zenith.core.Feature f) || f.enabled();
		}

		/** Its size {w, h}, or null when there's nothing to draw. */
		int[] size(boolean sample);

		void draw(GuiGraphicsExtractor g, int x, int y, boolean sample);

		/** Kept by its middle rather than its left edge, so it stays centered as its text changes width. */
		default boolean centered() {
			return false;
		}

		/** Empty space at each side, left out on a bar. */
		default int inset() {
			return 0;
		}

		/** Sits with the hotbar, and moves up with it over a bottom bar wherever you've put it. */
		default boolean ridesHotbar() {
			return false;
		}

		/** Whether its opacity can be changed: the health and mana bars stay solid. */
		default boolean fades() {
			return true;
		}

		/** Whether the editor's trash bin can switch it off. */
		default boolean removable() {
			return this instanceof dev.zenith.core.Feature;
		}

		/** Switches it off (the trash bin); it comes back from its setting. */
		default void turnOff() {
			if (this instanceof dev.zenith.core.Feature f) f.setEnabled(false);
		}

		/** The part of it that can be stretched, {width, height}; null when it can only be scaled. */
		default int[] stretch() {
			return null;
		}

		default void stretch(int w, int h) {
		}

		/** Back to the size it started at. */
		default void unstretch() {
		}

		/** Shown in the editor even when "hide what's not on screen" is on. */
		default boolean keepInEditor() {
			return false;
		}
	}

	/** Keep measurement and drawing on one snapshot of expensive, changing row data. */
	public interface PreparedElement extends Element {
		Layout prepare(boolean sample);

		@Override default int[] size(boolean sample) {
			Layout layout = prepare(sample);
			return layout == null ? null : layout.size();
		}

		@Override default void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
			Layout layout = prepare(sample);
			if (layout != null) layout.paint().draw(g, x, y);
		}
	}

	public record Layout(int[] size, Painter paint) {}

	@FunctionalInterface
	public interface Painter {
		void draw(GuiGraphicsExtractor g, int x, int y);
	}

	private static final List<Element> ELEMENTS = new ArrayList<>();
	/** Each element's {x, y, w, h}, in the order they were drawn last frame. */
	private static final java.util.Map<Element, int[]> DRAWN = new java.util.LinkedHashMap<>();
	private static long drawnAt;

	/** What's on screen now and where; empty while the HUD is hidden and nothing draws it. */
	public static java.util.Map<Element, int[]> drawn() {
		return net.minecraft.util.Util.getMillis() - drawnAt < 1000 ? DRAWN : java.util.Map.of();
	}
	/** The element being drawn, whose look the box and text take; null between them. */
	private static Element drawing;

	static Config.HudLook look() {
		return drawing == null ? new Config.HudLook() : Config.get().hudLook(drawing.id());
	}

	/** How solid the box behind the element being drawn is; its text stays as it is. */
	static float drawingOpacity() {
		return drawing == null ? 1f : opacity(drawing);
	}

	static float drawingScale() {
		return drawing == null ? 1f : scale(drawing);
	}

	/** Whether the element being drawn has its box on. */
	public static boolean boxed() {
		// On a bar, the bar is the box.
		return !inBar && look().box;
	}

	private Hud() {
	}

	public static Element byId(String id) {
		for (Element e : ELEMENTS) if (e.id().equals(id)) return e;
		return null;
	}

	public static boolean editing() {
		return net.minecraft.client.Minecraft.getInstance().screen instanceof HudEditorScreen;
	}

	/** Whether a piece is short enough to sit on a bar. */
	static boolean dockable(Element e) {
		int[] s = e.size(true);
		return s != null && s[1] <= 16 && !e.ridesHotbar();
	}

	private static boolean inBar;

	static void paintDocked(GuiGraphicsExtractor g, Element e, float x, float y, float scale, boolean sample) {
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x - e.inset() * scale, y);
		pose.scale(scale, scale);
		drawing = e;
		inBar = true;
		Draw.shadow = look().shadow;
		try {
			e.draw(g, 0, 0, sample);
		} finally {
			drawing = null;
			inBar = false;
			Draw.shadow = false;
			pose.popMatrix();
		}
	}

	public static void register(Element e) {
		ELEMENTS.add(e);
	}

	public static List<Element> elements() {
		return ELEMENTS;
	}

	/** Where an element of this size goes on a screen of this size, kept fully on screen. */
	public static int[] place(Element e, int w, int h, int screenW, int screenH) {
		float[] f = Config.get().hud.get(e.layoutKey());
		float fx = f == null || f.length < 2 ? e.defaultX() : f[0], fy = f == null || f.length < 2 ? e.defaultY() : f[1];
		int x = Math.round(fx * screenW) - (e.centered() ? w / 2 : 0), y = Math.round(fy * screenH);
		return new int[]{Math.clamp(x, 0, Math.max(0, screenW - w)), Math.clamp(y, 0, Math.max(0, screenH - h))};
	}

	/** Whether a bottom bar pushes this up: what rides the hotbar, and whatever is in the lower third. */
	private static boolean lifted(Element e, int y, int h, int screenH) {
		return e.ridesHotbar() || y + h / 2 > screenH * 2 / 3;
	}

	/** Puts an element where it was dragged to, on screen. */
	public static void move(Element e, int x, int y, int screenW, int screenH) {
		int[] s = e.size(true);
		move(e, x, y, s == null ? 0 : Math.round(s[0] * scale(e)), s == null ? 0 : Math.round(s[1] * scale(e)), screenW, screenH);
	}

	/** The same, for one that's this big on screen now. */
	static void move(Element e, int x, int y, int w, int h, int screenW, int screenH) {
		if (e.centered()) x += w / 2;
		// Kept as where it would be with no bar.
		int bar = dev.zenith.feature.TopBar.height();
		if (dev.zenith.feature.TopBar.atBottom() && lifted(e, y + bar, h, screenH)) y += bar;
		Config.get().hud.put(e.layoutKey(), new float[]{x / (float) Math.max(1, screenW), y / (float) Math.max(1, screenH)});
	}

	public static void reset(Element e) {
		Config.get().hud.remove(e.layoutKey());
		Config.get().hudScale.remove(e.layoutKey());
		e.unstretch();
	}

	public static final float MIN_SCALE = 0.5f, MAX_SCALE = 3f;

	/** An element's size: 1 is normal. */
	public static float scale(Element e) {
		Float s = Config.get().hudScale.get(e.layoutKey());
		return s == null ? 1f : Math.clamp(s, MIN_SCALE, MAX_SCALE);
	}

	/** How solid an element is, 0.1 to 1. */
	public static float opacity(Element e) {
		if (!e.fades()) return 1f;
		Float o = Config.get().hudOpacity.get(e.layoutKey());
		return o == null ? 1f : Math.clamp(o, 0.1f, 1f);
	}

	/** Makes an element more solid (positive steps) or more see-through, 5% at a time. */
	public static void fade(Element e, int steps) {
		if (!e.fades()) return;
		float next = Math.clamp(Math.round((opacity(e) + steps * 0.05f) * 20) / 20f, 0.1f, 1f);
		if (next > 0.999f) Config.get().hudOpacity.remove(e.layoutKey());
		else Config.get().hudOpacity.put(e.layoutKey(), next);
	}

	/** Makes an element bigger (positive steps) or smaller, a tenth at a time. */
	public static void resize(Element e, int steps) {
		float next = Math.round((scale(e) + steps * 0.1f) * 10) / 10f;
		next = Math.clamp(next, MIN_SCALE, MAX_SCALE);
		if (Math.abs(next - 1f) < 0.001f) Config.get().hudScale.remove(e.layoutKey());
		else Config.get().hudScale.put(e.layoutKey(), next);
	}

	/** Where an element sits on screen at its size: {x, y, w, h}, or null when it has nothing to show. */
	public static int[] box(Element e, boolean sample, int screenW, int screenH) {
		return box(e, e.size(sample), screenW, screenH);
	}

	private static int[] box(Element e, int[] s, int screenW, int screenH) {
		if (s == null) return null;
		float sc = scale(e);
		int w = Math.round(s[0] * sc), h = Math.round(s[1] * sc);
		int[] at = place(e, w, h, screenW, screenH);
		// Nothing sits under the bar.
		int bar = dev.zenith.feature.TopBar.height();
		if (dev.zenith.feature.TopBar.atTop() && at[1] < bar) at[1] = bar + 1;
		if (dev.zenith.feature.TopBar.atBottom()) {
			if (lifted(e, at[1], h, screenH)) at[1] -= bar;
			at[1] = Math.clamp(at[1], 0, Math.max(0, screenH - bar - h));
		}
		return new int[]{at[0], at[1], w, h};
	}

	/** Draws an element at its place and size; returns its box, or null when there was nothing to draw. */
	public static int[] draw(GuiGraphicsExtractor g, Element e, boolean sample) {
		if (BarLayout.docked(e) && BarLayout.active()) return null;
		Layout layout = null;
		if (e instanceof PreparedElement prepared) {
			layout = prepared.prepare(sample);
			if (layout == null) return null;
		}
		int[] b = box(e, layout == null ? e.size(sample) : layout.size(), g.guiWidth(), g.guiHeight());
		if (b == null) return null;
		float sc = scale(e);
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(b[0], b[1]);
		pose.scale(sc, sc);
		drawing = e;
		Draw.shadow = look().shadow;
		try {
			if (layout != null) layout.paint().draw(g, 0, 0);
			else e.draw(g, 0, 0, sample);
		} finally {
			drawing = null;
			Draw.shadow = false;
			pose.popMatrix();
		}
		return b;
	}

	/** Draws every element that has something to show, where it's been put, at its size. */
	public static void drawAll(GuiGraphicsExtractor g) {
		// The editor draws its own samples.
		if (editing()) return;
		DRAWN.clear();
		drawnAt = net.minecraft.util.Util.getMillis();
		for (Element e : ELEMENTS) {
			int[] b = draw(g, e, false);
			if (b != null) DRAWN.put(e, b);
		}
	}
}
