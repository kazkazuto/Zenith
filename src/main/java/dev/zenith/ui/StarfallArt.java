package dev.zenith.ui;

import dev.zenith.Config;
import dev.zenith.feature.Panel;
import dev.zenith.feature.starfall.StarfallBook;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** How Starfall looks: little four-point stars joined into a constellation, on Zenith's dark rounded surfaces. */
public final class StarfallArt {
	public static final int GOLD = 0xFFFFD385;
	public static final int WIDTH = 192;
	/** Where each star of the panel's constellation sits, up and down. */
	private static final int[] SKY = {8, 3, 11, 6, 2, 10, 4, 12, 7, 3, 9, 5};

	private StarfallArt() {
	}

	/** Six 64px vector sprites from tools/starfall.svg, sampled with linear filtering at the HUD scale. */
	private static final Identifier ICONS = Identifier.fromNamespaceAndPath("zenith", "textures/gui/starfall.png");
	private static final int ZENITH = 0, TARGET = 1, MINED = 2, PENDING = 3, COMET = 4, PIN = 5;

	private static void icon(GuiGraphicsExtractor g, int tile, int cx, int cy, int size, int color) {
		g.blit(RenderPipelines.GUI_TEXTURED, ICONS, cx - size / 2, cy - size / 2, tile * 64f, 0f,
				size, size, 64, 64, 384, 64, Anim.withAlpha(color, Draw.alpha));
	}

	public static void star(GuiGraphicsExtractor g, int cx, int cy, int r, int color) {
		icon(g, MINED, cx, cy, r * 2 + 2, color);
	}

	/** A dotted join between two stars, {@code share} of the way drawn. */
	private static void join(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int color, float share) {
		int steps = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));
		for (int i = 4; i < steps * share - 3; i += 2)
			Draw.rect(g, x1 + (x2 - x1) * i / steps, y1 + (y2 - y1) * i / steps, 1, 1, color);
	}

	private static float pulse(long now) {
		return .5f + .5f * (float) Math.sin(now % 1400 / 1400.0 * Math.PI * 2);
	}

	private static void bar(GuiGraphicsExtractor g, int x, int y, int w, float share, int color) {
		Draw.round(g, x, y, w, 3, 1, 0x40FFFFFF);
		int filled = Math.round(w * Math.clamp(share, 0f, 1f));
		if (filled > 0) Draw.round(g, x, y, Math.max(2, filled), 3, 1, color);
	}

	private static boolean details(StarfallBook book, boolean wanted) {
		return wanted && book.tally(false).runs > 0;
	}

	private static int accent(boolean end) {
		return FriendsScreen.bright(FriendsScreen.tone(Config.get().friendsTheme, end));
	}

	private static void glass(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, float alpha, int tint) {
		int a = FriendsScreen.base(false), b = FriendsScreen.base(true);
		if ((tint & 0xFFFFFF) != 0) {
			a = Anim.lerpColor(a, tint, .52f);
			b = Anim.lerpColor(b, tint, .52f);
		}
		Draw.round(g, x, y + 2, w, h, r, Anim.withAlpha(0x45030914, alpha));
		FriendsScreen.gradient(g, x, y, w, h, r, Anim.withAlpha(a, alpha), Anim.withAlpha(b, alpha));
		Draw.roundOutline(g, x, y, w, h, r, Anim.withAlpha(0x42FFFFFF, alpha));
	}

	private static int height(StarfallBook book, long now, boolean details) {
		return 44 + (book.chain() > 0 ? 28 : 0) + (book.boostLeft(now) > 0 ? 22 : 0)
				+ (book.pin() != null ? 35 : 0) + (details(book, details) ? 29 : 0);
	}

	public static int[] size(StarfallBook book, long now, boolean details) {
		return new int[]{WIDTH, height(book, now, details)};
	}

	private static void metric(GuiGraphicsExtractor g, Font font, int cx, int y, String label, String value, int color) {
		Draw.textCentered(g, font, label, cx, y, Theme.MUTED);
		Draw.textCentered(g, font, value, cx, y + 11, color);
	}

	public static void panel(GuiGraphicsExtractor g, Font font, int x, int y, StarfallBook book, long now, boolean details) {
		int a = accent(false), b = accent(true), text = HudStyle.text();
		int left = x + 9, right = x + WIDTH - 9, span = right - left;
		var look = Hud.look();
		float opacity = Hud.boxed() ? (float) Math.pow(look.opacity / 100f, .25) * Hud.drawingOpacity() : 0;
		if (opacity > 0) glass(g, x, y, WIDTH, height(book, now, details), 8, opacity, look.color);
		var t = book.tally(false);
		icon(g, ZENITH, left + 7, y + 12, 21, 0xFFFFFFFF);
		Draw.textScaled(g, font, "Starfall", left + 22, y + 7, 1.2f, text);
		String run = t.runs > 0 ? "Run " + t.runs : "Orion";
		int chip = font.width(run) + 12;
		Draw.round(g, right - chip, y + 5, chip, 14, 5, Anim.withAlpha(a, .15f));
		Draw.textRight(g, font, run, right - 6, y + 8, a);

		int at = y + 24, chain = book.chain(), mined = book.mined();
		if (chain > 0) {
			Draw.round(g, left - 2, at, span + 4, 25, 5, Anim.withAlpha(0xBD09091A, opacity));
			for (int i = 0; i < 21; i++)
				Draw.rect(g, left + 3 + (i * 47) % (span - 6), at + 3 + (i * i + 17 * i) % 19, 1, 1,
						Anim.withAlpha(i % 3 == 0 ? a : b, opacity * (i % 3 == 0 ? .38f : .17f)));
			int step = span - 20;
			for (int i = 0; i < chain; i++) {
				float part = i / (float) Math.max(1, chain - 1);
				int color = Anim.lerpColor(a, b, part);
				int sx = left + 10 + (chain == 1 ? step / 2 : Math.round(step * part)), sy = at + 6 + SKY[i] * 4 / 5;
				if (i + 1 < chain) {
					int nx = left + 10 + Math.round(step * (i + 1f) / (chain - 1));
					join(g, sx, sy, nx, at + 6 + SKY[i + 1] * 4 / 5, i < mined ? color : 0x60C3CBE0, 1f);
				}
				if (i < mined) {
					icon(g, MINED, sx, sy, 12, color);
					star(g, sx, sy, 2, 0xFFFFFFFF);
				} else if (i == mined && book.waiting().isEmpty()) {
					icon(g, MINED, sx, sy, 23, Anim.withAlpha(GOLD, .22f + .44f * pulse(now)));
					icon(g, TARGET, sx, sy, 18, 0xFFFFFFFF);
				} else icon(g, PENDING, sx, sy, 10, 0xCDFFFFFF);
			}
			at += 28;
		}
		String state = "Read the sky to begin";
		int color = Theme.MUTED;
		if (!book.waiting().isEmpty()) {
			String boss = book.waiting();
			state = "Defeat " + (boss.contains(",") ? boss.substring(0, boss.indexOf(',')) : boss);
			color = Theme.BAD;
		} else if (book.ready()) {
			state = "Sky ready";
			color = Theme.GOOD;
		} else if (chain > 0) {
			state = "Mine star " + Math.min(chain, mined + 1);
			color = GOLD;
		}
		String count = chain > 0 ? mined + "/" + chain + " mined" : "";
		Draw.text(g, font, Draw.fit(font, state, span - 5 - font.width(count)), left, at + 2, color);
		Draw.textRight(g, font, count, right, at + 2, text);
		at += 15;

		long boost = book.boostLeft(now);
		if (boost > 0) {
			icon(g, COMET, left + 6, at + 6, 14, 0xFFFFFFFF);
			Draw.text(g, font, "Dragonfall  +" + book.boost() + " MF", left + 17, at + 2, GOLD);
			Draw.textRight(g, font, Panel.time(boost), right, at + 2, text);
			bar(g, left, at + 14, span, book.boostShare(now), GOLD);
			at += 22;
		}
		var pin = book.pin();
		if (pin != null) {
			int leftToGo = pin.info().left(pin.reward());
			boolean guaranteed = pin.reward().within() > 0;
			String remaining = guaranteed ? leftToGo == 0 ? "Due" : leftToGo + " left" : "";
			Draw.round(g, left - 3, at, span + 6, 33, 5, Anim.withAlpha(b, .1f * opacity));
			icon(g, PIN, left + 6, at + 8, 13, 0xFFFFFFFF);
			Draw.text(g, font, Draw.fit(font, pin.reward().item(), span - 24 - font.width(remaining)), left + 17, at + 4, text);
			Draw.textRight(g, font, remaining, right - 3, at + 4, leftToGo == 0 ? Theme.GOOD : b);
			String chance = pin.reward().chance();
			Draw.text(g, font, Draw.fit(font, pin.creature(), span - 12 - font.width(chance)), left + 3, at + 16, Theme.MUTED);
			Draw.textRight(g, font, chance, right - 3, at + 16, b);
			if (guaranteed) bar(g, left + 3, at + 27, span - 6, pin.info().progress(pin.reward()), b);
			at += 35;
		}
		if (details(book, details)) {
			Draw.rect(g, left, at + 3, span, 1, 0x32FFFFFF);
			int col = span / 3;
			for (int i = 1; i <= 2; i++) Draw.rect(g, left + col * i, at + 10, 1, 16, 0x24FFFFFF);
			metric(g, font, left + col / 2, at + 8, "Full skies", Integer.toString(t.constellations), text);
			metric(g, font, x + WIDTH / 2, at + 8, "Best", t.bestMs > 0 ? Panel.time(t.bestMs) : "—", text);
			metric(g, font, right - col / 2, at + 8, "Runs/h", t.huntMs < 30_000 ? "—" :
					String.format(java.util.Locale.US, "%.1f", t.runs * 3_600_000.0 / t.huntMs), b);
		}
	}

	public static void health(GuiGraphicsExtractor g, Font font, int x, int y, String name, String hp, double share, String left) {
		var look = Hud.look();
		if (Hud.boxed() && look.opacity > 0)
			glass(g, x, y, WIDTH, 46, 7, (float) Math.pow(look.opacity / 100f, .25) * Hud.drawingOpacity(), look.color);
		int color = share > .5 ? 0xFF60EDAC : share > .25 ? GOLD : 0xFFFF687C;
		int pct = Math.clamp((int) Math.ceil(share * 100), 1, 100);
		icon(g, ZENITH, x + 14, y + 10, 14, 0xFFFFFFFF);
		Draw.text(g, font, Draw.fit(font, name, WIDTH - 31), x + 23, y + 6, accent(false));
		String beside = left.isEmpty() ? pct + "%" : left + "  " + pct + "%";
		float scale = Math.min(1.55f, (WIDTH - 24f - font.width(beside)) / Math.max(1, font.width(hp)));
		Draw.textScaled(g, font, hp, x + 9, y + 18, scale, HudStyle.text());
		Draw.textRight(g, font, beside, x + WIDTH - 9, y + 20, color);
		Draw.round(g, x + 9, y + 34, WIDTH - 18, 6, 2, 0x88060813);
		int width = Math.max(2, (int) Math.round((WIDTH - 18) * share));
		FriendsScreen.gradient(g, x + 9, y + 34, width, 6, 2, color, Anim.lerpColor(color, 0xFF140D2D, .35f));
		for (int i = 1; i < 4; i++) Draw.rect(g, x + 9 + (WIDTH - 18) * i / 4, y + 34, 1, 6, 0x70060813);
	}

	/** A name and a detail on a small glass tag, pointing down at its spot. */
	public static void mark(GuiGraphicsExtractor g, Font font, float x, float y, String label, String detail, int color, float size) {
		int w = 22 + font.width(label) + font.width(detail), h = 19;
		float margin = Math.min(g.guiWidth() / 2f, (w / 2f + 3) * size);
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(Math.clamp(x, margin, g.guiWidth() - margin), Math.clamp(y, (h + 9) * size, (float) g.guiHeight()));
		pose.scale(size, size);
		int left = -w / 2, top = -h - 6, cy = top + h / 2;
		glass(g, left, top, w, h, 6, .92f, 0);
		Draw.roundOutline(g, left, top, w, h, 6, Anim.withAlpha(color, .55f));
		Draw.text(g, font, label, left + 7, cy - 4, Theme.TEXT);
		Draw.rect(g, left + 11 + font.width(label), cy - 5, 1, 10, 0x42FFFFFF);
		Draw.textRight(g, font, detail, left + w - 7, cy - 4, color);
		for (int i = 0; i < 4; i++) Draw.rect(g, -3 + i, -6 + i, 7 - i * 2, 1, color);
		pose.popMatrix();
	}

	public static void tag(GuiGraphicsExtractor g, Font font, float x, float y, int number, int of, double away, boolean next, float size) {
		String label = (next ? "Star " : "") + number + "/" + of;
		String distance = (away < 10 ? String.format(java.util.Locale.US, "%.1f", away) : Long.toString(Math.round(away))) + "m";
		int w = 40 + font.width(label) + font.width(distance), h = next ? 21 : 17;
		float scale = size * (next ? 1f : .84f);
		float margin = Math.min(g.guiWidth() / 2f, (w / 2f + 3) * scale);
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(Math.clamp(x, margin, g.guiWidth() - margin), Math.clamp(y, (h + 9) * scale, (float) g.guiHeight()));
		pose.scale(scale, scale);
		int left = -w / 2, top = -h - 6, cy = top + h / 2;
		int color = next ? GOLD : accent(true);
		glass(g, left, top, w, h, 6, next ? .96f : .78f, 0);
		if (next) {
			Draw.roundOutline(g, left, top, w, h, 6, Anim.withAlpha(color, .45f + .3f * pulse(System.currentTimeMillis())));
			icon(g, TARGET, left + 11, cy, 18, 0xFFFFFFFF);
		} else icon(g, PENDING, left + 11, cy, 13, color);
		Draw.text(g, font, label, left + 21, cy - 4, Theme.TEXT);
		Draw.rect(g, left + 26 + font.width(label), cy - 5, 1, 10, 0x42FFFFFF);
		Draw.textRight(g, font, distance, left + w - 7, cy - 4, color);
		for (int i = 0; i < 4; i++) Draw.rect(g, -3 + i, -6 + i, 7 - i * 2, 1, color);
		pose.popMatrix();
	}

	/** One measured layout for the editor preview and live titles, including their animated lifetime. */
	public static Hud.Layout banner(Font font, String heading, String detail, boolean phase, long age, long life, float scale, float maxWidth, dev.zenith.feature.starfall.OrionMob mob) {
		int rank = mob == null ? 0 : mob.tier().ordinal();
		String title = Draw.fit(font, heading, 212);
		String hint = Draw.fit(font, detail, 268);
		float titleSize = Math.min(1.55f, 268f / Math.max(1, font.width(title)));
		int width = 60 + Math.max(Math.max(116, font.width(hint)), (int) Math.ceil(font.width(title) * titleSize));
		float zoom = Math.min(scale * (mob == null ? 1 : .86f + rank * .08f), maxWidth / (width + 4));
		int height = hint.isEmpty() ? 34 : 44;
		return new Hud.Layout(new int[]{Math.round((width + 4) * zoom), Math.round((height + 4) * zoom)}, (g, x, y) -> {
			float in = Anim.out(Anim.clamp01((age + 40) / Math.min(220f, life / 3f)));
			float out = Anim.clamp01((life - age) / Math.min(340f, life / 3f));
			float before = Draw.alpha;
			var pose = g.pose();
			pose.pushMatrix();
			try {
				pose.translate(x, y);
				pose.scale(zoom, zoom);
				pose.translate(2, 2 - (1 - in) * 6);
				Draw.alpha = before * Math.min(in, out);
				int accent = mob != null ? mob.tier().color : phase ? GOLD : accent(false);
				float pulse = .5f + .5f * (float) Math.sin(age * .008);
				if (Hud.boxed()) {
					float opacity = Hud.drawingOpacity();
					Draw.round(g, -2, -2, width + 4, height + 4, 12, Anim.withAlpha(accent, (.16f + rank * .06f * pulse) * opacity));
					glass(g, 0, 0, width, height, 10, .96f * opacity, Hud.look().color);
					Draw.roundOutline(g, 0, 0, width, height, 10, Anim.withAlpha(accent, .6f * opacity));
				}
				int mid = height / 2;
				Draw.round(g, 6, mid - 14, 32, 28, 8, Anim.withAlpha(accent, .11f));
				icon(g, phase ? COMET : ZENITH, 22, mid, 26, 0xFFFFFFFF);
				star(g, 32, mid - 9, 3, accent);
				if (rank >= 2) {
					star(g, 10, mid + 8, 2 + Math.round(pulse * 2), accent);
					if (rank >= 3) {
						int sweep = (int) (age % 1200 * (width - 32) / 1200);
						star(g, 16 + sweep, 2, rank - 1, Anim.withAlpha(accent, .8f));
						if (rank >= 4) star(g, width - 16 - sweep, height - 2, 3, accent);
					}
				}
				Draw.rect(g, 42, mid - 10, 1, 20, Anim.withAlpha(accent, .32f));
				Draw.textScaled(g, font, title, 49, hint.isEmpty() ? mid - 6 : 8, titleSize, phase || mob != null ? accent : Theme.TEXT);
				if (!hint.isEmpty()) Draw.text(g, font, hint, 49, 25, 0xFFDFDDEB);
				int length = width - 60;
				Draw.rect(g, 49, height - 5, length, 1, 0x28FFFFFF);
				Draw.rect(g, 49, height - 5, Math.round(length * Anim.clamp01(1 - age / (float) life)), 1, accent);
			} finally {
				Draw.alpha = before;
				pose.popMatrix();
			}
		});
	}
}
