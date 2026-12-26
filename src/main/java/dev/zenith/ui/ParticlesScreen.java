package dev.zenith.ui;

import dev.zenith.Config;
import dev.zenith.cape.Capes;
import dev.zenith.cape.CapePreview;
import dev.zenith.feature.fx.Effects;
import dev.zenith.feature.fx.GlowPicture;
import dev.zenith.feature.fx.ParticleCosmetics;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/**
 * Picking particle cosmetics: a wall of moving pictures, your own player wearing them in the middle, and everything
 * about the one you wear on the right. Each cosmetic keeps its own setup.
 */
public final class ParticlesScreen extends Screen {
	private static final int HEAD = 34, GAP = 8, ROW = 25, CARD = 58;

	private record Press(int x, int y, int w, int h, Runnable run) {
	}

	/** A slider being dragged: where its track is and what it sets. */
	private record Drag(int x, int w, int low, int high, int step, IntConsumer set) {
	}

	/** How long the menu key brings this menu straight back, and how long it remembers its page, in milliseconds. */
	private static final long BACK = 120_000, REMEMBER = 600_000;
	private static long backUntil, rememberUntil;
	private static Effects.Slot lastSlot;
	private static float lastGrid, lastSide, lastYaw;

	/** Closed a moment ago to see how it looks? Then this menu again, on the same page; otherwise null. */
	public static ParticlesScreen resume() {
		return Util.getMillis() < backUntil ? new ParticlesScreen(new ZenithScreen()) : null;
	}

	private final Screen parent;
	private final List<Press> presses = new ArrayList<>();
	private final Map<String, Float> eased = new HashMap<>();
	/** The hex codes of the first and second color. */
	private final TextField[] hex = {code(), code()};
	private int typing = -1;
	private ColorPicker picker;
	private int picking = -1;
	private Drag drag;
	private boolean turning;
	private float yaw = 25;
	private long lastFrame = Util.getMillis();

	/** The page: a slot, or null for the menu's own settings. */
	private Effects.Slot slot = Effects.Slot.HEAD;
	private float gridScroll, sideScroll;
	private int gridMost, sideMost;
	private String tip;

	public ParticlesScreen(Screen parent) {
		super(Component.literal("Particle cosmetics"));
		this.parent = parent;
		if (Util.getMillis() < rememberUntil) {
			slot = lastSlot;
			gridScroll = lastGrid;
			sideScroll = lastSide;
			yaw = lastYaw;
		}
		sync();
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
		return Math.clamp(w() * 27 / 100, 122, 172);
	}

	private int stageW() {
		return Math.clamp(w() * 33 / 100, 112, 210);
	}

	private int gridW() {
		return w() - GAP * 4 - sideW() - stageW();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** Opens on a page; for the menu tests. */
	public ParticlesScreen page(Effects.Slot slot) {
		show(slot);
		return this;
	}

	public Effects.Slot slot() {
		return slot;
	}

	/** Opens the color picker of the first (0) or second (1) color. */
	public void pick(int which) {
		if (slot == null) return;
		Config.Fx fx = fx();
		int px = Math.max(4, left() + w() - GAP - sideW() - ColorPicker.WIDTH - 6), py = Math.clamp(top() + HEAD + 10 + which * 40, 4, Math.max(4, height - ColorPicker.HEIGHT - 4));
		picker = new ColorPicker("fx" + which, px, py, which == 0 ? fx.color : fx.color2, rgb -> color(which, rgb & 0xFFFFFF));
		picking = which;
		typing = -1;
	}

	private Config.Fx fx() {
		return Config.get().fx(slot);
	}

	private void color(int which, int rgb) {
		Config.Fx fx = fx();
		if (which == 0) {
			fx.color = rgb;
			fx.rainbow = false;
		} else {
			fx.color2 = rgb;
			fx.rainbow2 = false;
		}
		if (typing != which) hex[which].set(ColorPicker.hex(rgb));
	}

	private void show(Effects.Slot next) {
		slot = next;
		sure = false;
		gridScroll = sideScroll = 0;
		close();
		if (next == Effects.Slot.BACK) yaw = 205;
		else if (next != null) yaw = 25;
		sync();
	}

	private void sync() {
		if (slot == null) return;
		hex[0].set(ColorPicker.hex(fx().color));
		hex[1].set(ColorPicker.hex(fx().color2));
	}

	private void close() {
		picker = null;
		picking = typing = -1;
	}

	private void wear(Effects.Style style) {
		Config.get().wearFx(slot, style);
		sideScroll = 0;
		close();
		sync();
		Config.save();
	}

	// ------------------------------------------------------------------ drawing

	/** A surface color at the panel's opacity. */
	private static int glass(int color) {
		return Anim.withAlpha(color, Config.get().fxMenuPanel / 100f);
	}

	/** Cards sit on the panel, so they're thinner still, or the two together would be solid again. */
	private static int card(int color) {
		return Anim.withAlpha(color, Config.get().fxMenuPanel / 100f * 0.7f);
	}

	private float ease(String key, boolean on) {
		float now = eased.getOrDefault(key, on ? 1f : 0f), next = now + ((on ? 1f : 0f) - now) * 0.3f;
		eased.put(key, Math.abs(next - (on ? 1f : 0f)) < 0.01f ? on ? 1f : 0f : next);
		return next;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		// Only as dark as you've set it, instead of the game's own dark blur.
		if (minecraft.level == null) super.extractBackground(g, mouseX, mouseY, partialTick);
		Draw.rect(g, 0, 0, width, height, Config.get().fxMenuDim * 255 / 100 << 24);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int realX, int realY, float partialTick) {
		Theme.refresh();
		presses.clear();
		tip = null;
		long now = Util.getMillis();
		if (Config.get().fxMenuSpin && !turning) yaw += Math.min(100, now - lastFrame) * 0.018f;
		lastFrame = now;
		int x = left(), y = top(), w = w(), h = h();
		// Nothing under an open color picker lights up.
		boolean covered = picker != null && picker.over(realX, realY);
		int mouseX = covered ? -999 : realX, mouseY = covered ? -999 : realY;
		Draw.round(g, x, y, w, h, 10, glass(Theme.PANEL | 0xFF000000));
		Draw.outline(g, x, y, w, h, 10, (px, py) -> Theme.accentSoft(px, py, 0.55f));
		header(g, x, y, w, mouseX, mouseY);
		int top = y + HEAD, tall = h - HEAD - GAP;
		if (slot == null) menuSettings(g, x + GAP, top, gridW() + GAP + sideW(), tall, mouseX, mouseY);
		else {
			grid(g, x + GAP, top, gridW(), tall, mouseX, mouseY);
			side(g, x + w - GAP - sideW(), top, sideW(), tall, mouseX, mouseY);
		}
		stage(g, slot == null ? x + w - GAP - stageW() : x + GAP * 2 + gridW(), top, stageW(), tall, mouseX, mouseY);
		if (picker != null) {
			g.nextStratum();
			picker.draw(g);
			int bx = picker.x + ColorPicker.PAD + 22, bw = ColorPicker.WIDTH - ColorPicker.PAD * 2 - 22;
			Draw.round(g, bx, picker.hexY(), bw, 16, 5, 0xFF242833);
			hex[picking].draw(g, font, bx, picker.hexY(), bw, 0xFFECEEF4, typing == picking);
		} else if (tip != null) {
			g.nextStratum();
			Draw.tooltip(g, font, tip, realX, realY, width, height);
		}
	}

	private void header(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my) {
		boolean roomy = w > 470;
		int tx = x + 12;
		if (roomy) {
			Draw.text(g, font, "Particle cosmetics", tx, y + 13, Theme.TEXT);
			tx += font.width("Particle cosmetics") + 16;
		}
		for (int i = 0; i < 4; i++) {
			Effects.Slot s = i < 3 ? Effects.Slot.values()[i] : null;
			String name = s == null ? "Settings" : s.label;
			boolean worn = s != null && !Config.get().fx(s).style.isEmpty(), on = s == slot;
			int tw = font.width(name) + 18 + (worn ? 7 : 0);
			boolean over = Draw.inside(mx, my, tx, y + 8, tw, 18);
			float lit = ease("tab" + i, on);
			Draw.round(g, tx, y + 8, tw, 18, 9, glass(over ? Theme.FIELD_HOVER : Theme.FIELD));
			if (lit > 0) Draw.round(g, tx, y + 8, tw, 18, 9, Anim.withAlpha(Theme.accent(tx, y), lit * 0.55f));
			Draw.text(g, font, name, tx + 9, y + 13, on || over ? Theme.TEXT : Theme.MUTED);
			// A dot on the pages where you're wearing something.
			if (worn) Draw.circle(g, tx + tw - 8, y + 17, 2, 0xFF000000 | Config.get().fx(s).color);
			press(tx, y + 8, tw, 18, () -> show(s));
			tx += tw + 5;
		}
		// To the Zenith menu; Done and Esc go to the game, to look at yourself.
		if (parent != null && minecraft.level != null) {
			String back = tx + 128 < x + w ? "‹ Menu" : "‹";
			int bw = font.width(back) + 14, bx = x + w - 65 - bw;
			boolean overBack = Draw.inside(mx, my, bx, y + 8, bw, 18);
			Draw.round(g, bx, y + 8, bw, 18, 9, glass(overBack ? Theme.FIELD_HOVER : Theme.FIELD));
			Draw.textCentered(g, font, back, bx + bw / 2, y + 13, overBack ? Theme.TEXT : Theme.MUTED);
			if (overBack) tip = "Back to the Zenith menu";
			press(bx, y + 8, bw, 18, () -> {
				backUntil = 0;
				minecraft.setScreen(parent);
			});
		}
		boolean over = Draw.inside(mx, my, x + w - 60, y + 8, 50, 18);
		if (over && minecraft.level != null) tip = "See it on yourself. The menu key brings you back here.";
		Draw.round(g, x + w - 60, y + 8, 50, 18, 9, glass(over ? Theme.FIELD_HOVER : Theme.FIELD));
		Draw.textCentered(g, font, "Done", x + w - 35, y + 13, over ? Theme.TEXT : Theme.MUTED);
		press(x + w - 60, y + 8, 50, 18, this::onClose);
	}

	private void grid(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
		int across = Math.max(1, (w + 6) / (CARD + 6)), cw = (w - (across - 1) * 6) / across, ch = Math.min(92, cw + 12);
		List<Effects.Style> shown = new ArrayList<>();
		shown.add(null);
		for (Effects.Style s : Effects.ALL) if (s.slot() == slot) shown.add(s);
		int rows = (shown.size() + across - 1) / across;
		gridMost = Math.max(0, rows * (ch + 6) - 6 - h);
		gridScroll = Math.clamp(gridScroll, 0, gridMost);
		String worn = fx().style;
		double t = Util.getMillis() / 1000.0;
		boolean inside = Draw.inside(mx, my, x, y, w, h);
		g.enableScissor(x, y, x + w, y + h);
		for (int i = 0; i < shown.size(); i++) {
			Effects.Style s = shown.get(i);
			int cx = x + i % across * (cw + 6), cy = y + i / across * (ch + 6) - Math.round(gridScroll);
			if (cy + ch < y || cy > y + h) continue;
			boolean on = s == null ? worn.isEmpty() : worn.equals(s.id()), over = inside && Draw.inside(mx, my, cx, cy, cw, ch);
			float hover = ease("card" + slot + i, over);
			Draw.round(g, cx, cy, cw, ch, 7, card(Anim.lerpColor(Theme.CARD, Theme.CARD_HOVER, hover)));
			if (on) {
				Draw.round(g, cx, cy, cw, ch, 7, Anim.withAlpha(Theme.accent(cx, cy), 0.16f));
				Draw.outline(g, cx, cy, cw, ch, 7, Theme::accent);
			}
			if (s == null) {
				Draw.circle(g, cx + cw / 2, cy + (ch - 14) / 2, 11, Theme.FAINT);
				Draw.circle(g, cx + cw / 2, cy + (ch - 14) / 2, 9, Theme.CARD);
				Draw.rect(g, cx + cw / 2 - 6, cy + (ch - 14) / 2 - 1, 12, 2, Theme.FAINT);
			} else {
				double from = s.slot() == Effects.Slot.BACK ? 180 + Math.sin(t * 0.8) * 14 : 205;
				GlowPicture.draw(g, s, Config.get().fxLook(s), cx + 2, cy + 2, cw - 4, ch - 17, t, from);
			}
			// A long name is written a little smaller rather than cut off.
			String name = s == null ? "None" : s.name();
			float small = Math.clamp((cw - 6f) / font.width(name), 0.7f, 1f);
			name = Draw.fit(font, name, Math.round((cw - 4) / small));
			Draw.textScaled(g, font, name, cx + (cw - font.width(name) * small) / 2, cy + ch - 12 + (1 - small) * 4, small, on || over ? Theme.TEXT : Theme.MUTED);
			int from = Math.max(y, cy), to = Math.min(y + h, cy + ch);
			press(cx, from, cw, to - from, () -> wear(s));
		}
		g.disableScissor();
		bar(g, x + w + 2, y, h, gridScroll, gridMost);
	}

	private static void bar(GuiGraphicsExtractor g, int x, int y, int h, float at, int most) {
		if (most <= 0) return;
		int size = Math.max(16, h * h / (h + most));
		Draw.round(g, x, y + Math.round((h - size) * at / most), 3, size, 1, Theme.FAINT);
	}

	/** You, in your own skin and cape, wearing all of it. */
	private void stage(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
		Draw.round(g, x, y, w, h, 8, card(Theme.CARD));
		Config c = Config.get();
		Capes.preview(c.fxMenuCape ? Capes.mine() : null);
		Capes.previewLong = c.capeLong;
		Capes.previewPhysics = c.capePhysics;
		double time = Util.getMillis() / 1000.0;
		var state = new ParticleCosmetics.PreviewState();
		state.time = time;
		for (Effects.Slot s : Effects.Slot.values()) if (!c.fx(s).style.isEmpty()) state.worn.add(c.fx(s));
		state.skin = CapePreview.skin();
		state.showHat = state.showJacket = state.showLeftPants = state.showRightPants = state.showLeftSleeve = state.showRightSleeve = true;
		state.showCape = c.fxMenuCape;
		state.id = Capes.PREVIEW_ID;
		state.boundingBoxWidth = 0.6f;
		state.boundingBoxHeight = 1.8f;
		state.eyeHeight = 1.62f;
		state.bodyRot = 180;
		state.ageInTicks = (float) (time % 10000 * 20);
		state.capeFlap = 8f + (float) Math.sin(time * 1.8) * 6f;
		state.capeLean = 3f + (float) Math.sin(time * 1.1) * 2f;
		// Room for a halo above, an aura either side.
		float scale = Math.min((h - 26) / 3.05f, w / 2.5f);
		Quaternionf camera = new Quaternionf().rotateX((float) Math.toRadians(-8));
		Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI).mul(camera).rotateY((float) Math.toRadians(-yaw - 180));
		g.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
		g.entity(state, scale, new Vector3f(0, 1.2f, 0), rotation, camera, x, y, x + w, y + h - 12);
		g.disableScissor();
		Draw.textCentered(g, font, Draw.fit(font, "Drag to turn", w - 8), x + w / 2, y + h - 13, Theme.FAINT);
	}

	private void side(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
		Draw.round(g, x, y, w, h, 8, card(Theme.CARD));
		Config.Fx fx = fx();
		Effects.Style style = Effects.byId(slot, fx.style);
		int ix = x + 9, iw = w - 18;
		if (style == null) {
			int ty = y + h / 2 - 16;
			for (String line : Draw.wrap(font, "Pick a cosmetic to put it on and make it your own.", iw)) {
				Draw.textCentered(g, font, line, x + w / 2, ty, Theme.MUTED);
				ty += 11;
			}
			return;
		}
		boolean inside = Draw.inside(mx, my, x, y, w, h);
		if (!inside) mx = -999;
		g.enableScissor(x, y + 1, x + w, y + h - 1);
		clipTop = y;
		clipBottom = y + h;
		int from = y + 9 - Math.round(sideScroll), yy = from;
		Draw.text(g, font, style.name(), ix, yy, Theme.TEXT);
		yy += 16;
		yy = colorRow(g, ix, yy, iw, 0, "Color 1", fx.color, fx.rainbow, mx, my, () -> fx().rainbow = !fx().rainbow);
		yy = colorRow(g, ix, yy, iw, 1, "Color 2", fx.color2, fx.rainbow2, mx, my, () -> fx().rainbow2 = !fx().rainbow2);
		yy = button(g, ix, yy, iw, "Swap colors", mx, my, () -> {
			int a = fx().color;
			boolean r = fx().rainbow;
			fx().color = fx().color2;
			fx().rainbow = fx().rainbow2;
			fx().color2 = a;
			fx().rainbow2 = r;
			close();
			sync();
		}) + 4;
		yy = slider(g, ix, yy, iw, "Size", fx.size + "%", fx.size, 50, 200, 5, mx, my, v -> fx().size = v);
		yy = slider(g, ix, yy, iw, "Speed", fx.speed + "%", fx.speed, 10, 300, 10, mx, my, v -> fx().speed = v);
		yy = slider(g, ix, yy, iw, "Glow", fx.glow + "%", fx.glow, 0, 200, 5, mx, my, v -> fx().glow = v);
		yy = slider(g, ix, yy, iw, "Sparkles", fx.sparkles + "%", fx.sparkles, 0, 300, 10, mx, my, v -> fx().sparkles = v);
		yy = slider(g, ix, yy, iw, "Opacity", fx.opacity + "%", fx.opacity, 10, 100, 5, mx, my, v -> fx().opacity = v);
		yy = slider(g, ix, yy, iw, "Height", (fx.height > 0 ? "+" : "") + fx.height, fx.height, -50, 50, 1, mx, my, v -> fx().height = v);
		if (Effects.cape(style.id())) {
			Config c = Config.get();
			yy = row(g, ix, yy, iw, "Wavy cloth", "Moves like the wavy cloaks as you walk", () -> c.fxWavy, mx, my, () -> c.fxWavy = !c.fxWavy);
			if (c.fxWavy) yy = slider(g, ix, yy, iw, "Waviness", c.fxWave + "%", c.fxWave, 0, 100, 1, mx, my, v -> c.fxWave = v);
		}
		yy = button(g, ix, yy + 2, iw, "Reset to default", mx, my, () -> {
			fx().copy(Config.Fx.of(style));
			close();
			sync();
		});
		g.disableScissor();
		sideMost = Math.max(0, yy - from + 14 - h);
		sideScroll = Math.clamp(sideScroll, 0, sideMost);
		bar(g, x + w - 5, y + 6, h - 12, sideScroll, sideMost);
		clipTop = Integer.MIN_VALUE;
		clipBottom = Integer.MAX_VALUE;
	}

	private int colorRow(GuiGraphicsExtractor g, int x, int y, int w, int which, String name, int color, boolean rainbow, int mx, int my, Runnable flip) {
		Draw.text(g, font, name, x, y + 2, Theme.MUTED);
		// Rainbow is a small pill beside the name.
		String word = "Rainbow";
		int rw = font.width(word) + 12, rx = x + w - rw;
		boolean over = Draw.inside(mx, my, rx, y - 1, rw, 14);
		Draw.round(g, rx, y - 1, rw, 14, 7, glass(over ? Theme.FIELD_HOVER : Theme.FIELD));
		if (rainbow) Draw.outline(g, rx, y - 1, rw, 14, 7, (px, py) -> 0xFF000000 | java.awt.Color.HSBtoRGB(((px - rx) / (float) rw + Util.getMillis() % 4000 / 4000f) % 1f, 0.7f, 1f));
		Draw.textCentered(g, font, word, rx + rw / 2, y + 2, rainbow ? Theme.TEXT : Theme.FAINT);
		if (over) tip = "Run this color through the rainbow";
		press(rx, y - 1, rw, 14, () -> {
			flip.run();
			close();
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

	private double clickX;
	/** The box being typed in when the mouse was pressed. */
	private int was = -1;

	/** The first click into a code selects all of it, ready to type or paste over; the next one places the cursor. */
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

	private int slider(GuiGraphicsExtractor g, int x, int y, int w, String name, String value, int at, int low, int high, int step, int mx, int my, IntConsumer set) {
		Draw.text(g, font, name, x, y, Theme.MUTED);
		Draw.textRight(g, font, value, x + w, y, Theme.TEXT);
		int ty = y + 13, knob = x + 4 + Math.round((w - 8) * (at - low) / (float) (high - low));
		boolean over = drag != null && drag.x == x && y == dragY || drag == null && Draw.inside(mx, my, x, y + 8, w, 13);
		Draw.round(g, x, ty, w, 4, 2, Theme.FIELD_HOVER);
		Draw.round(g, x, ty, knob - x, 4, 2, Theme.accent(x, ty));
		Draw.circle(g, knob, ty + 2, over ? 5 : 4, 0xFFFFFFFF);
		press(x, y + 8, w, 13, () -> {
			close();
			dragY = y;
			drag = new Drag(x, w, low, high, step, set);
			slide(clickX);
		});
		return y + ROW;
	}

	private int dragY;

	private void slide(double mx) {
		double part = Math.clamp((mx - drag.x - 4) / (drag.w - 8), 0, 1);
		drag.set.accept(Math.clamp(Math.round((drag.low + part * (drag.high - drag.low)) / drag.step) * drag.step, drag.low, drag.high));
	}

	/** A switch on one line, for the narrow side. */
	private int row(GuiGraphicsExtractor g, int x, int y, int w, String name, String about, BooleanSupplier on, int mx, int my, Runnable flip) {
		boolean over = Draw.inside(mx, my, x, y, w, 14);
		Draw.text(g, font, name, x, y + 3, over ? Theme.TEXT : Theme.MUTED);
		Draw.toggle(g, x + w - 24, y + 1, ease(name, on.getAsBoolean()), over ? 1f : 0f);
		if (over) tip = about;
		press(x, y, w, 14, flip);
		return y + 21;
	}

	private int toggle(GuiGraphicsExtractor g, int x, int y, int w, String name, String about, BooleanSupplier on, int mx, int my, Runnable flip) {
		boolean over = Draw.inside(mx, my, x, y, w, 30);
		Draw.round(g, x, y, w, 30, 7, card(over ? Theme.CARD_HOVER : Theme.CARD));
		Draw.text(g, font, name, x + 10, y + 6, Theme.TEXT);
		Draw.text(g, font, Draw.fit(font, about, w - 56), x + 10, y + 17, Theme.MUTED);
		Draw.toggle(g, x + w - 34, y + 9, ease(name, on.getAsBoolean()), over ? 1f : 0f);
		press(x, y, w, 30, flip);
		return y + 36;
	}

	/** Whether the reset-all button has been pressed once. */
	private boolean sure;

	private void menuSettings(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
		Config c = Config.get();
		g.enableScissor(x, y, x + w, y + h);
		int from = y - Math.round(gridScroll), yy = from;
		Draw.round(g, x, yy, w, 62, 7, card(Theme.CARD));
		int sy = slider(g, x + 10, yy + 8, w - 20, "Background darkness", c.fxMenuDim + "%", c.fxMenuDim, 0, 100, 1, mx, my, v -> c.fxMenuDim = v);
		slider(g, x + 10, sy + 2, w - 20, "Menu opacity", c.fxMenuPanel + "%", c.fxMenuPanel, 10, 100, 1, mx, my, v -> c.fxMenuPanel = v);
		yy += 68;
		yy = toggle(g, x, yy, w, "Show other players' particles", "See what other Zenith users wear.", () -> c.fxOthers, mx, my, () -> c.fxOthers = !c.fxOthers);
		yy = toggle(g, x, yy, w, "Turn the preview", "Your player turns slowly by itself.", () -> c.fxMenuSpin, mx, my, () -> c.fxMenuSpin = !c.fxMenuSpin);
		yy = toggle(g, x, yy, w, "Cape in the preview", "Wear your cape while picking.", () -> c.fxMenuCape, mx, my, () -> c.fxMenuCape = !c.fxMenuCape);
		yy = button(g, x, yy, w, sure ? "Click again to reset them all" : "Reset every cosmetic to its default look", mx, my, () -> {
			sure = !sure;
			if (sure) return;
			c.fxSaved.clear();
			for (Effects.Slot s : Effects.Slot.values()) {
				Effects.Style style = Effects.byId(s, c.fx(s).style);
				if (style != null) c.fx(s).copy(Config.Fx.of(style));
			}
		});
		g.disableScissor();
		gridMost = Math.max(0, yy - from - 6 - h);
		gridScroll = Math.clamp(gridScroll, 0, gridMost);
	}

	// ------------------------------------------------------------------ mouse and keys

	/** Things scrolled out of their box can't be clicked. */
	private int clipTop = Integer.MIN_VALUE, clipBottom = Integer.MAX_VALUE;

	private void press(int x, int y, int w, int h, Runnable run) {
		int from = Math.max(y, clipTop), to = Math.min(y + h, clipBottom);
		if (to > from) presses.add(new Press(x, from, w, to - from, run));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mx = event.x(), my = event.y();
		clickX = mx;
		if (picker != null) {
			if (picker.over(mx, my)) {
				was = typing;
				if (picker.overHex(mx, my)) {
					enter(picking, picker.x + ColorPicker.PAD + 22, ColorPicker.WIDTH - ColorPicker.PAD * 2 - 22);
				} else {
					was = typing = -1;
					picker.press(mx, my);
				}
				return true;
			}
			// The chip that opened it closes it; anything else closes it and is pressed too.
			for (Press p : presses) if (Draw.inside(mx, my, p.x, p.y, p.w, p.h)) {
				p.run.run();
				return true;
			}
			close();
			return true;
		}
		was = typing;
		typing = -1;
		for (Press p : presses) if (Draw.inside(mx, my, p.x, p.y, p.w, p.h)) {
			p.run.run();
			return true;
		}
		int sx = slot == null ? left() + w() - GAP - stageW() : left() + GAP * 2 + gridW();
		if (Draw.inside(mx, my, sx, top() + HEAD, stageW(), h() - HEAD - GAP)) {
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
		if (drag != null) Config.save();
		drag = null;
		turning = false;
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		if (picker != null) return true;
		if (slot != null && mx >= left() + w() - GAP - sideW()) sideScroll = Math.clamp(sideScroll - (float) dy * 18, 0, sideMost);
		else gridScroll = Math.clamp(gridScroll - (float) dy * 26, 0, gridMost);
		return true;
	}

	/** A finished code colors the cosmetic at once. */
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
		var menu = net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.getBoundKeyOf(dev.zenith.Zenith.MENU_KEY);
		if (menu.getType() == com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM && menu.getValue() == event.key() && dev.zenith.Keys.allows(dev.zenith.Zenith.MENU_KEY)) {
			onClose();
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
		// Into the game rather than back a menu, so you can go back and forth with one key.
		if (minecraft.level == null) {
			minecraft.setScreen(parent);
			return;
		}
		backUntil = Util.getMillis() + BACK;
		minecraft.setScreen(null);
	}

	@Override
	public void removed() {
		Config.save();
		Capes.preview(null);
		lastSlot = slot;
		lastGrid = gridScroll;
		lastSide = sideScroll;
		lastYaw = yaw;
		rememberUntil = Util.getMillis() + REMEMBER;
		super.removed();
	}
}
