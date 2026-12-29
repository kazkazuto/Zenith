package dev.zenith.ui;

import dev.zenith.Config;
import dev.zenith.feature.fx.Glow;
import dev.zenith.feature.fx.GlowPicture;
import dev.zenith.feature.fx.KillEffects;
import dev.zenith.feature.fx.KillEffects.Kind;
import dev.zenith.feature.fx.KillStyles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;

/** Picking kill effects: a page for each kind of kill, every effect playing on its card, a figure dying of the one you chose, and its settings. */
public final class KillEffectsScreen extends FrostedScreen {
	private static final int HEAD = 34, GAP = 8, ROW = 25, CARD = 58;
	/** How long the figure stands before it dies again, in seconds. */
	private static final double STANDS = 0.7, REST = 0.35;

	private record Press(int x, int y, int w, int h, Runnable run) {
	}

	private record Drag(int x, int y, int w, int low, int high, int step, IntConsumer set, Runnable done) {
	}

	private final Screen parent;
	private final List<Press> presses = new ArrayList<>();
	private final Map<String, Float> eased = new HashMap<>();
	private final TextField[] hex = {code(), code()};
	private int typing = -1, was = -1, picking = -1;
	private ColorPicker picker;
	private Drag drag;
	private Kind kind = Kind.SLAYER;
	private float gridScroll, sideScroll, yaw = 20;
	private int gridMost, sideMost;
	private boolean turning, small;
	private double clickX;
	private String tip;
	private int clipTop = Integer.MIN_VALUE, clipBottom = Integer.MAX_VALUE;
	private long begun = Util.getMillis();

	public KillEffectsScreen(Screen parent) {
		super(Component.literal("Kill effects"));
		this.parent = parent;
		sync();
	}

	public static void open() {
		var mc = Minecraft.getInstance();
		mc.setScreen(new KillEffectsScreen(mc.screen));
	}

	public static KillEffectsScreen preview() {
		return new KillEffectsScreen(null);
	}

	private static TextField code() {
		return new TextField(7).only(c -> c == '#' || Character.digit(c, 16) >= 0);
	}

	// ------------------------------------------------------------------ where everything is

	private int w() {
		return Math.min(width - 16, 640);
	}

	private int h() {
		return Math.min(height - 16, 370);
	}

	private int left() {
		return (width - w()) / 2;
	}

	private int top() {
		return (height - h()) / 2;
	}

	private int sideW() {
		return Math.clamp(w() * 27 / 100, 118, 172);
	}

	private int stageW() {
		return Math.clamp(w() * 31 / 100, 96, 200);
	}

	private int gridW() {
		return w() - GAP * 4 - sideW() - stageW();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** Opens on a page; for the menu tests. */
	public KillEffectsScreen page(Kind next) {
		kind = next;
		gridScroll = sideScroll = 0;
		begun = Util.getMillis();
		close();
		sync();
		return this;
	}

	public Kind kind() {
		return kind;
	}

	private Config.KillLook look() {
		return Config.get().kill(kind);
	}

	private Config.Fx fx() {
		return look().fx;
	}

	public void choose(String style) {
		Config.get().chooseKill(kind, style);
		sideScroll = 0;
		begun = Util.getMillis() - (long) (STANDS * 1000);
		close();
		sync();
		Config.save();
		hear();
	}

	private void hear() {
		var style = KillStyles.byId(look().style);
		KillEffects.sound(look(), style == null && look().style.equals(KillStyles.RANDOM) ? KillStyles.ALL.getFirst() : style, 1);
	}

	/** Opens the color picker of the first (0) or second (1) color. */
	public void pick(int which) {
		int px = Math.max(4, left() + w() - GAP - sideW() - ColorPicker.WIDTH - 6), py = Math.clamp(top() + HEAD + 10 + which * 40, 4, Math.max(4, height - ColorPicker.HEIGHT - 4));
		picker = new ColorPicker("kill" + which, px, py, which == 0 ? fx().color : fx().color2, rgb -> color(which, rgb & 0xFFFFFF));
		picking = which;
		typing = -1;
	}

	private void color(int which, int rgb) {
		if (which == 0) {
			fx().color = rgb;
			fx().rainbow = false;
		} else {
			fx().color2 = rgb;
			fx().rainbow2 = false;
		}
		if (typing != which) hex[which].set(ColorPicker.hex(rgb));
	}

	private void sync() {
		hex[0].set(ColorPicker.hex(fx().color));
		hex[1].set(ColorPicker.hex(fx().color2));
	}

	private void close() {
		picker = null;
		picking = typing = -1;
	}

	// ------------------------------------------------------------------ drawing

	private static int glass(int color) {
		return Anim.withAlpha(color, 0.8f);
	}

	private static int card(int color) {
		return Anim.withAlpha(color, 0.56f);
	}

	private float ease(String key, boolean on) {
		float now = eased.getOrDefault(key, on ? 1f : 0f), next = now + ((on ? 1f : 0f) - now) * 0.3f;
		eased.put(key, Math.abs(next - (on ? 1f : 0f)) < 0.01f ? on ? 1f : 0f : next);
		return next;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int realX, int realY, float partialTick) {
		Theme.refresh();
		presses.clear();
		tip = null;
		int x = left(), y = top(), w = w(), h = h();
		boolean covered = picker != null && picker.over(realX, realY);
		int mx = covered ? -999 : realX, my = covered ? -999 : realY;
		glassPanel(g, x, y, w, h);
		small = w < 430;
		header(g, x, y, w, mx, my);
		int top = y + HEAD, tall = h - HEAD - GAP;
		grid(g, x + GAP, top, gridW(), tall, mx, my);
		stage(g, x + GAP * 2 + gridW(), top, stageW(), tall, mx, my);
		side(g, x + w - GAP - sideW(), top, sideW(), tall, mx, my);
		if (picker != null) {
			g.nextStratum();
			picker.draw(g);
			int bx = picker.x + ColorPicker.PAD + 22, bw = ColorPicker.WIDTH - ColorPicker.PAD * 2 - 22;
			Draw.round(g, bx, picker.hexY(), bw, 16, 5, 0xFF242833);
			hex[picking].draw(g, font, bx, picker.hexY(), bw, 0xFFECEEF4, typing == picking);
		} else if (tip != null) {
			g.nextStratum();
			MenuTooltip.panel(g, font, tip, realX, realY, width, height);
		}
	}

	private void header(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my) {
		int tx = x + 10;
		if (w > 560) {
			Draw.text(g, font, "Kill effects", tx + 2, y + 13, Theme.TEXT);
			tx += font.width("Kill effects") + 14;
		}
		String[] shorter = {"Slayers", "Dragons", "Minis", "Mobs"};
		for (Kind k : Kind.values()) {
			String name = small ? shorter[k.ordinal()] : k.label;
			int tw = font.width(name) + (small ? 12 : 18);
			boolean on = k == kind, over = Draw.inside(mx, my, tx, y + 8, tw, 18);
			float lit = ease("tab" + k, on);
			Draw.round(g, tx, y + 8, tw, 18, 9, glass(over ? Theme.FIELD_HOVER : Theme.FIELD));
			if (lit > 0) Draw.round(g, tx, y + 8, tw, 18, 9, Anim.withAlpha(Theme.accent(tx, y), lit * 0.55f));
			Draw.text(g, font, name, tx + (small ? 6 : 9), y + 13, on || over ? Theme.TEXT : Theme.MUTED);
			press(tx, y + 8, tw, 18, () -> page(k));
			tx += tw + 5;
		}
		int bx = x + w - 54;
		boolean over = Draw.inside(mx, my, bx, y + 8, 44, 18);
		Draw.round(g, bx, y + 8, 44, 18, 9, glass(over ? Theme.FIELD_HOVER : Theme.FIELD));
		Draw.textCentered(g, font, "Done", bx + 22, y + 13, over ? Theme.TEXT : Theme.MUTED);
		press(bx, y + 8, 44, 18, this::onClose);
	}

	private void grid(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
		int across = Math.max(1, (w + 6) / (CARD + 6)), cw = (w - (across - 1) * 6) / across, ch = Math.min(92, cw + 12);
		List<String> shown = new ArrayList<>(List.of("", KillStyles.RANDOM));
		for (KillStyles.Style s : KillStyles.ALL) shown.add(s.id());
		int rows = (shown.size() + across - 1) / across;
		gridMost = Math.max(0, rows * (ch + 6) - 6 - h);
		gridScroll = Math.clamp(gridScroll, 0, gridMost);
		String chosen = look().style;
		double t = Util.getMillis() / 1000.0;
		boolean inside = Draw.inside(mx, my, x, y, w, h);
		g.enableScissor(x, y, x + w, y + h);
		for (int i = 0; i < shown.size(); i++) {
			String id = shown.get(i);
			int cx = x + i % across * (cw + 6), cy = y + i / across * (ch + 6) - Math.round(gridScroll);
			if (cy + ch < y || cy > y + h) continue;
			boolean on = chosen.equals(id), over = inside && Draw.inside(mx, my, cx, cy, cw, ch);
			Draw.round(g, cx, cy, cw, ch, 7, card(Anim.lerpColor(Theme.CARD, Theme.CARD_HOVER, ease("card" + i, over))));
			if (on) {
				Draw.round(g, cx, cy, cw, ch, 7, Anim.withAlpha(Theme.accent(cx, cy), 0.16f));
				Draw.outline(g, cx, cy, cw, ch, 7, Theme::accent);
			}
			KillStyles.Style s = id.equals(KillStyles.RANDOM) ? KillStyles.ALL.get(Math.floorMod((int) (t / 1.6), KillStyles.ALL.size())) : KillStyles.byId(id);
			if (s == null) {
				Draw.circle(g, cx + cw / 2, cy + (ch - 14) / 2, 11, Theme.FAINT);
				Draw.circle(g, cx + cw / 2, cy + (ch - 14) / 2, 9, Theme.CARD);
				Draw.rect(g, cx + cw / 2 - 6, cy + (ch - 14) / 2 - 1, 12, 2, Theme.FAINT);
			} else {
				// Each at its own moment, so the wall never flashes all together.
				double life = s.life(), at = id.equals(KillStyles.RANDOM) ? t % 1.6 / 1.6 * life * 0.8 : 0.06 * life + (t + i * 0.77) % (life * 0.78);
				Config.Fx fx = id.equals(KillStyles.RANDOM) ? KillStyles.look(s) : on ? look().fx : saved(id, s);
				GlowPicture.draw(g, fx, cx + 2, cy + 2, cw - 4, ch - 17, at * 100 / fx.speed, 0.4, 20, high(s, 1.15), 3.5 * wide(s), glow -> KillStyles.draw(s, glow, 100.0 / fx.size, 7));
			}
			String name = id.isEmpty() ? "None" : id.equals(KillStyles.RANDOM) ? "Random" : s.name();
			float less = Math.clamp((cw - 6f) / font.width(name), 0.7f, 1f);
			name = Draw.fit(font, name, Math.round((cw - 4) / less));
			Draw.textScaled(g, font, name, cx + (cw - font.width(name) * less) / 2, cy + ch - 12 + (1 - less) * 4, less, on || over ? Theme.TEXT : Theme.MUTED);
			int from = Math.max(y, cy), to = Math.min(y + h, cy + ch);
			if (to > from) press(cx, from, cw, to - from, () -> choose(id));
		}
		g.disableScissor();
		Scrollbar.draw(g, x + w + 2, y, h, h+gridMost, gridScroll, v -> gridScroll=v);
	}

	private Config.Fx saved(String id, KillStyles.Style s) {
		Config.Fx fx = Config.get().killSaved.get(kind.name() + "/" + id);
		return fx == null ? KillStyles.look(s) : fx;
	}


	/** Fireworks go off well overhead, so their pictures look higher up from further back. */
	private static double high(KillStyles.Style s, double usual) {
		return s != null && s.id().equals("fireworks") ? 2.5 : usual;
	}

	private static double wide(KillStyles.Style s) {
		return s.id().equals("fireworks") ? 1.75 : 1;
	}

	/** A plain figure standing, struck, and gone, over and over. */
	private void stage(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
		Draw.round(g, x, y, w, h, 8, card(Theme.CARD));
		Config.KillLook look = look();
		double t = (Util.getMillis() - begun) / 1000.0;
		boolean random = look.style.equals(KillStyles.RANDOM), none = look.style.isEmpty();
		// Random moves on to another one each time round.
		double round = 0, life = 1;
		KillStyles.Style style = KillStyles.byId(look.style);
		int turn = 0;
		if (random) {
			double each = STANDS + 2.8 * 100 / look.fx.speed + REST;
			turn = (int) (t / each);
			style = KillStyles.ALL.get(turn * 5 % KillStyles.ALL.size());
		}
		if (style != null) life = (random ? 2.8 : style.life()) * 100 / look.fx.speed;
		round = STANDS + life + REST;
		if (!random) turn = (int) (t / round);
		double at = none ? 0 : t % round;
		KillStyles.Style now = style;
		int seed = turn * 37 + 5;
		boolean light = kind == Kind.MOB;
		Config.Fx fx = random && style != null ? KillEffects.mixed(look, style) : look.fx;
		int floor = small ? 24 : 26;
		g.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
		double blocks = 3.3 * Math.max(1, look.fx.size / 125.0) * (h > w * 1.4 ? 1 : 1.15);
		double middle = high(now, 1.35);
		if (now != null) blocks *= wide(now);
		if (at < STANDS + 0.09) figure(g, x, y, w, h - floor, at, middle, blocks);
		if (!none && at >= STANDS) GlowPicture.draw(g, fx, x, y, w, h - floor, at - STANDS, light ? 0.75 : 1, yaw, middle, blocks, glow -> KillStyles.draw(now, glow, 1, seed));
		g.disableScissor();
		String play = minecraft.level == null ? "Hear it" : small ? "Try it" : "Try it in the world";
		int bw = Math.min(w - 12, font.width(play) + 20), bx = x + (w - bw) / 2, by = y + h - 22;
		boolean over = Draw.inside(mx, my, bx, by, bw, 16);
		Draw.round(g, bx, by, bw, 16, 8, glass(over ? Theme.FIELD_HOVER : Theme.FIELD));
		Draw.textCentered(g, font, play, bx + bw / 2, by + 4, none ? Theme.FAINT : over ? Theme.TEXT : Theme.MUTED);
		if (over && !none && minecraft.level != null) tip = "Plays it in front of you";
		if (!none) press(bx, by, bw, 16, () -> {
			if (minecraft.level == null) {
				hear();
				return;
			}
			minecraft.setScreen(null);
			KillEffects.demo(kind);
		});
	}

	private static final Config.Fx CLAY = new Config.Fx();

	static {
		CLAY.color = 0x8C93A8;
		CLAY.color2 = 0xC9CEDB;
		CLAY.clean();
	}

	private void figure(GuiGraphicsExtractor g, int x, int y, int w, int h, double at, double middle, double blocks) {
		double struck = Math.clamp((at - STANDS + 0.14) / 0.14, 0, 1), in = Math.clamp(at / 0.18, 0, 1), sway = Math.sin(at * 7) * 0.02;
		GlowPicture.draw(g, CLAY, x, y, w, h, 0, 1, yaw, middle, blocks, glow -> {
			double[][] parts = {{0, 1.65, 0, 0.25, 0.25, 0.25}, {0, 1.05, 0, 0.25, 0.36, 0.13}, {-0.37, 1.06 + sway, 0, 0.115, 0.35, 0.12}, {0.37, 1.06 - sway, 0, 0.115, 0.35, 0.12},
					{-0.13, 0.35, 0, 0.12, 0.34, 0.12}, {0.13, 0.35, 0, 0.12, 0.34, 0.12}};
			for (int i = 0; i < parts.length; i++) box(glow, parts[i], i == 0 ? 1 : i == 1 ? 0.45 : 0.7, in, struck);
		});
	}

	private static void box(Glow g, double[] b, double mix, double alpha, double struck) {
		for (int axis = 0; axis < 3; axis++) for (int side = -1; side <= 1; side += 2) {
			double[] n = new double[3], u = new double[3], v = new double[3], at = {b[0], b[1], b[2]};
			n[axis] = side;
			u[(axis + 1) % 3] = b[3 + (axis + 1) % 3];
			v[(axis + 2) % 3] = b[3 + (axis + 2) % 3];
			at[axis] += side * b[3 + axis];
			if (g.away(at, n[0], n[1], n[2])) continue;
			int c = struck > 0 ? g.own(0xFF6B6B, alpha, 0.1 + n[1] * 0.2 + n[2] * 0.12) : g.soft(mix, alpha, n[0], n[1], n[2]);
			g.face(add(at, u, v, -1, -1), add(at, u, v, 1, -1), add(at, u, v, 1, 1), add(at, u, v, -1, 1), c, c, c, c);
		}
	}

	private static double[] add(double[] at, double[] u, double[] v, int a, int b) {
		return new double[]{at[0] + u[0] * a + v[0] * b, at[1] + u[1] * a + v[1] * b, at[2] + u[2] * a + v[2] * b};
	}

	private void side(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
		Draw.round(g, x, y, w, h, 8, card(Theme.CARD));
		Config.KillLook look = look();
		KillStyles.Style style = KillStyles.byId(look.style);
		boolean random = look.style.equals(KillStyles.RANDOM);
		int ix = x + 9, iw = w - 18;
		if (style == null && !random) {
			List<String> lines = Draw.wrap(font, "Nothing plays on " + kind.label.toLowerCase(java.util.Locale.ROOT) + ". Pick an effect to change that.", iw);
			int ty = y + h / 2 - lines.size() * 6;
			for (String line : lines) {
				Draw.textCentered(g, font, line, x + w / 2, ty, Theme.MUTED);
				ty += 11;
			}
			sideMost = 0;
			return;
		}
		if (!Draw.inside(mx, my, x, y, w, h)) mx = -999;
		g.enableScissor(x, y + 1, x + w, y + h - 1);
		clipTop = y;
		clipBottom = y + h;
		Config.Fx fx = look.fx;
		int from = y + 9 - Math.round(sideScroll), yy = from;
		Draw.text(g, font, random ? "Random" : style.name(), ix, yy, Theme.TEXT);
		yy += 16;
		if (random) {
			for (String line : Draw.wrap(font, "A different effect each kill, in its own colors.", iw)) {
				Draw.text(g, font, line, ix, yy, Theme.MUTED);
				yy += 11;
			}
			yy += 5;
		} else {
			yy = colorRow(g, ix, yy, iw, 0, "Color 1", fx.color, fx.rainbow, mx, my, () -> fx().rainbow = !fx().rainbow);
			yy = colorRow(g, ix, yy, iw, 1, "Color 2", fx.color2, fx.rainbow2, mx, my, () -> fx().rainbow2 = !fx().rainbow2);
		}
		int sound = KillEffects.soundIndex(look.sound);
		Draw.text(g, font, "Sound", ix, yy, Theme.MUTED);
		yy += 12;
		boolean over = Draw.inside(mx, my, ix, yy, iw, 16);
		Draw.round(g, ix, yy, iw, 16, 5, glass(over ? Theme.FIELD_HOVER : Theme.FIELD));
		Draw.text(g, font, "‹", ix + 6, yy + 4, Theme.MUTED);
		Draw.textRight(g, font, "›", ix + iw - 6, yy + 4, Theme.MUTED);
		Draw.textCentered(g, font, Draw.fit(font, KillEffects.SOUNDS[sound][0], iw - 28), ix + iw / 2, yy + 4, Theme.TEXT);
		if (over) tip = "Click for the next sound, or the left side for the one before";
		int middle = ix + iw / 3;
		press(ix, yy, iw, 16, () -> {
			int next = Math.floorMod(KillEffects.soundIndex(look().sound) + (clickX < middle ? -1 : 1), KillEffects.SOUNDS.length);
			look().sound = KillEffects.SOUNDS[next][1];
			Config.save();
			hear();
		});
		yy += 24;
		if (!look.sound.equals("-")) yy = slider(g, ix, yy, iw, "Volume", look.volume + "%", look.volume, 0, 100, 5, mx, my, v -> look().volume = v, this::hear);
		yy = slider(g, ix, yy, iw, "Size", fx.size + "%", fx.size, 50, 200, 5, mx, my, v -> fx().size = v, null);
		yy = slider(g, ix, yy, iw, "Amount", fx.sparkles + "%", fx.sparkles, 20, 300, 10, mx, my, v -> fx().sparkles = v, null);
		yy = slider(g, ix, yy, iw, "Speed", fx.speed + "%", fx.speed, 30, 300, 10, mx, my, v -> fx().speed = v, null);
		yy = slider(g, ix, yy, iw, "Glow", fx.glow + "%", fx.glow, 0, 200, 5, mx, my, v -> fx().glow = v, null);
		yy = slider(g, ix, yy, iw, "Opacity", fx.opacity + "%", fx.opacity, 10, 100, 5, mx, my, v -> fx().opacity = v, null);
		yy = button(g, ix, yy + 2, iw, "Reset to default", mx, my, () -> {
			var now = KillStyles.byId(look().style);
			fx().copy(now == null ? KillStyles.look(KillStyles.ALL.getFirst()) : KillStyles.look(now));
			look().sound = "";
			look().volume = 100;
			close();
			sync();
			Config.save();
			hear();
		});
		yy = button(g, ix, yy, iw, "Use for every kill", mx, my, () -> {
			Config c = Config.get();
			for (Kind k : Kind.values()) if (k != kind) {
				c.chooseKill(k, look().style);
				c.kill(k).fx.copy(fx());
				c.kill(k).sound = look().sound;
				c.kill(k).volume = look().volume;
			}
			Config.save();
		});
		g.disableScissor();
		sideMost = Math.max(0, yy - from + 14 - h);
		sideScroll = Math.clamp(sideScroll, 0, sideMost);
		Scrollbar.draw(g, x + w - 5, y + 6, h - 12, h - 12+sideMost, sideScroll, v -> sideScroll=v);
		clipTop = Integer.MIN_VALUE;
		clipBottom = Integer.MAX_VALUE;
	}

	private int colorRow(GuiGraphicsExtractor g, int x, int y, int w, int which, String name, int color, boolean rainbow, int mx, int my, Runnable flip) {
		Draw.text(g, font, name, x, y + 2, Theme.MUTED);
		String word = "Rainbow";
		int rw = font.width(word) + 12, rx = x + w - rw;
		boolean over = Draw.inside(mx, my, rx, y - 1, rw, 14);
		Draw.round(g, rx, y - 1, rw, 14, 7, glass(over ? Theme.FIELD_HOVER : Theme.FIELD));
		if (rainbow) Draw.outline(g, rx, y - 1, rw, 14, 7, (px, py) -> 0xFF000000 | java.awt.Color.HSBtoRGB(((px - rx) / (float) rw + Util.getMillis() % 4000 / 4000f) % 1f, 0.7f, 1f));
		Draw.textCentered(g, font, word, rx + rw / 2, y + 2, rainbow ? Theme.TEXT : Theme.FAINT);
		if (over) tip = "A different color each kill";
		press(rx, y - 1, rw, 14, () -> {
			flip.run();
			close();
			Config.save();
		});
		int by = y + 16;
		int shown = rainbow ? java.awt.Color.HSBtoRGB(Util.getMillis() % 8000 / 8000f + which * 0.5f, 0.72f, 1f) : 0xFF000000 | color;
		boolean chip = Draw.inside(mx, my, x, by, 26, 16);
		Draw.round(g, x, by, 26, 16, 5, shown);
		Draw.roundOutline(g, x, by, 26, 16, 5, chip || picking == which ? Theme.TEXT : 0x40FFFFFF);
		if (chip) tip = "Open the color picker";
		press(x, by, 26, 16, () -> {
			if (picking == which) close();
			else pick(which);
		});
		int hx = x + 31, hw = w - 31;
		boolean here = typing == which && picker == null;
		Draw.round(g, hx, by, hw, 16, 5, glass(here || Draw.inside(mx, my, hx, by, hw, 16) ? Theme.FIELD_HOVER : Theme.FIELD));
		if (here) Draw.outline(g, hx, by, hw, 16, 5, Theme::accent);
		hex[which].draw(g, font, hx, by, hw, rainbow ? Theme.FAINT : Theme.TEXT, here);
		press(hx, by, hw, 16, () -> {
			if (picker != null) close();
			enter(which, hx, hw);
		});
		return by + 24;
	}

	private void enter(int which, int x, int w) {
		typing = which;
		if (was == which) hex[which].click(font, x, w, clickX, TextField.shiftHeld());
		else hex[which].selectAll();
	}

	private int button(GuiGraphicsExtractor g, int x, int y, int w, String text, int mx, int my, Runnable run) {
		boolean over = Draw.inside(mx, my, x, y, w, 16);
		Draw.round(g, x, y, w, 16, 5, glass(over ? Theme.FIELD_HOVER : Theme.FIELD));
		Draw.textCentered(g, font, Draw.fit(font, text, w - 6), x + w / 2, y + 4, over ? Theme.TEXT : Theme.MUTED);
		press(x, y, w, 16, run);
		return y + 22;
	}

	private int slider(GuiGraphicsExtractor g, int x, int y, int w, String name, String value, int at, int low, int high, int step, int mx, int my, IntConsumer set, Runnable done) {
		Draw.text(g, font, name, x, y, Theme.MUTED);
		Draw.textRight(g, font, value, x + w, y, Theme.TEXT);
		int ty = y + 13, knob = x + 4 + Math.round((w - 8) * (Math.clamp(at, low, high) - low) / (float) (high - low));
		boolean over = drag != null && drag.x == x && y == drag.y || drag == null && Draw.inside(mx, my, x, y + 8, w, 13);
		Draw.round(g, x, ty, w, 4, 2, Theme.FIELD_HOVER);
		Draw.round(g, x, ty, knob - x, 4, 2, Theme.accent(x, ty));
		Draw.circle(g, knob, ty + 2, over ? 5 : 4, 0xFFFFFFFF);
		press(x, y + 8, w, 13, () -> {
			close();
			drag = new Drag(x, y, w, low, high, step, set, done);
			slide(clickX);
		});
		return y + ROW;
	}

	private void slide(double mx) {
		double part = Math.clamp((mx - drag.x - 4) / (drag.w - 8), 0, 1);
		drag.set.accept((int) Math.clamp(Math.round((drag.low + part * (drag.high - drag.low)) / drag.step) * drag.step, drag.low, drag.high));
	}

	// ------------------------------------------------------------------ mouse and keys

	private void press(int x, int y, int w, int h, Runnable run) {
		int from = Math.max(y, clipTop), to = Math.min(y + h, clipBottom);
		if (to > from) presses.add(new Press(x, from, w, to - from, run));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mx = event.x(), my = event.y();
		clickX = mx;
		if (picker != null && picker.over(mx, my)) {
			was = typing;
			if (picker.overHex(mx, my)) enter(picking, picker.x + ColorPicker.PAD + 22, ColorPicker.WIDTH - ColorPicker.PAD * 2 - 22);
			else {
				was = typing = -1;
				picker.press(mx, my);
			}
			return true;
		}
		boolean open = picker != null;
		was = typing;
		typing = -1;
		for (Press p : presses) if (Draw.inside(mx, my, p.x, p.y, p.w, p.h)) {
			p.run.run();
			return true;
		}
		if (open) {
			close();
			return true;
		}
		if (Draw.inside(mx, my, left() + GAP * 2 + gridW(), top() + HEAD, stageW(), h() - HEAD - GAP)) {
			turning = true;
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (picker != null && typing < 0) picker.drag(event.x(), event.y());
		else if (drag != null) slide(event.x());
		else if (turning) yaw += (float) dx * 1.4f;
		else return super.mouseDragged(event, dx, dy);
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (picker != null) picker.release();
		if (drag != null) {
			Config.save();
			if (drag.done != null) drag.done.run();
		}
		drag = null;
		turning = false;
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		if (picker != null) return true;
		if (mx >= left() + w() - GAP - sideW()) sideScroll = Math.clamp(sideScroll - (float) dy * 18, 0, sideMost);
		else gridScroll = Math.clamp(gridScroll - (float) dy * 26, 0, gridMost);
		return true;
	}

	private void typed() {
		Integer rgb = ColorPicker.parse(hex[typing].text());
		if (rgb == null) return;
		color(typing, rgb & 0xFFFFFF);
		if (picker != null) picker.type(hex[typing].text());
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (typing >= 0) {
			if (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER || event.key() == GLFW.GLFW_KEY_ESCAPE) {
				typing = -1;
				sync();
				return true;
			}
			if (event.key() == GLFW.GLFW_KEY_TAB) {
				if (picker == null) {
					typing = 1 - typing;
					hex[typing].selectAll();
				}
				return true;
			}
			String before = hex[typing].text();
			if (hex[typing].key(event) && !hex[typing].text().equals(before)) typed();
			return true;
		}
		if (picker != null && event.key() == GLFW.GLFW_KEY_ESCAPE) {
			close();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (typing < 0) return super.charTyped(event);
		hex[typing].type(event.codepointAsString());
		typed();
		return true;
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}

	@Override
	public void removed() {
		Config.save();
		super.removed();
	}
}
