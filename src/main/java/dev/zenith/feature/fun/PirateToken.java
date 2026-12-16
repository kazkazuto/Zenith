package dev.zenith.feature.fun;

import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.ui.Anim;
import dev.zenith.ui.Draw;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;

import java.util.List;
import java.util.Random;

/**
 * Pirate token: every mob you kill has a 1 in 137,500 chance to find one, the odds of the treasure token in a chest.
 * A golden coin bursts up from the bottom of the screen in a beam of light, spinning, and settles big in the middle
 * with rays and sparkles behind it and the words over it, to a rising fanfare. Then a line in chat.
 */
public final class PirateToken {

	public static final int ODDS = 137_500;
	/** The boosts you can give yourself (your own dev hour), 1 being none. */
	public static final int[] BOOSTS = {1, 2, 5, 10, 25, 50, 100, 1_000, 10_000};

	/** Your chance right now: 1 in this many, with your own boost. */
	public static int odds() {
		return Math.max(1, Math.round(ODDS / (float) Math.max(1, Config.get().pirateBoost)));
	}
	private static final long LENGTH = 6_200;
	private static final Random RANDOM = new Random();
	private static final Sfx SFX = new Sfx();
	/** The gold rush's own sounds (fireworks and cheers), over the animation's. */
	private static final Sfx RUSH = new Sfx();
	private static long startedAt = -1;
	/** The fan-made reveal animation (downloaded once), and whether this showing uses it. */
	private static final FxVideo VIDEO = new FxVideo("pirate_token_v1.zip", 960, 540, 30);
	private static final net.minecraft.sounds.SoundEvent VIDEO_SOUND = net.minecraft.sounds.SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Zenith.ID, "pirate_token"));
	private static boolean video;
	private static net.minecraft.client.resources.sounds.SoundInstance playing;
	/** For recording a preview: a fixed time into the animation instead of the clock (-1 to use the clock). */
	public static long fixedT = -1;
	private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Zenith.ID, "textures/gui/pirate_token.png");
	/** Each sparkle: x (0-1), speed, phase, size. */
	private static final float[][] SPARKS = new float[70][4];

	private PirateToken() {
	}

	public static void init() {
		dev.zenith.feature.Advent.onKill(e -> {
			if (Config.get().pirateToken && RANDOM.nextInt(odds()) == 0) Minecraft.getInstance().execute(() -> {
				find();
				// The real thing: the pirate collectibles are yours for good. A find with your own boost on is just
				// for fun: it doesn't unlock them or count on the leaderboard.
				if (Config.get().pirateBoost <= 1) {
					dev.zenith.feature.Cosmetics.unlock("pirate");
					TokenBoard.found();
				}
			});
		});
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(Zenith.ID, "pirate_token"), (g, d) -> draw(g));
		// Fetch the animation ahead of time once the feature is on, so it's ready the moment you find one.
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (Config.get().pirateToken && Config.get().pirateTokenAnimation) VIDEO.ready();
		});
	}

	/** Plays the whole thing now (the kill roll's win, or the menu's preview). */
	public static void find() {
		long now = Util.getMillis();
		startedAt = now;
		for (float[] s : SPARKS) {
			s[0] = RANDOM.nextFloat();
			s[1] = 0.4f + RANDOM.nextFloat();
			s[2] = RANDOM.nextFloat();
			s[3] = 1 + RANDOM.nextInt(3);
		}
		video = Config.get().pirateTokenAnimation && VIDEO.ready();
		Minecraft mc0 = Minecraft.getInstance();
		if (video) {
			VIDEO.reset();
			SFX.stop();
			if (playing != null) mc0.getSoundManager().stop(playing);
			playing = net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(VIDEO_SOUND, 1f, 1f);
			mc0.getSoundManager().play(playing);
		} else SFX.start(now, List.of(
				new Sfx.Cue(0, SoundEvents.CHEST_OPEN, 0.8f, 1f),
				new Sfx.Cue(0, SoundEvents.BEACON_ACTIVATE, 1.6f, 0.7f),
				new Sfx.Cue(250, SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f, 1f),
				new Sfx.Cue(420, SoundEvents.AMETHYST_BLOCK_CHIME, 1.0f, 1f),
				new Sfx.Cue(590, SoundEvents.AMETHYST_BLOCK_CHIME, 1.25f, 1f),
				new Sfx.Cue(760, SoundEvents.AMETHYST_BLOCK_CHIME, 1.5f, 1f),
				new Sfx.Cue(900, SoundEvents.TOTEM_USE, 1.25f, 0.8f),
				new Sfx.Cue(900, SoundEvents.ARMOR_EQUIP_GOLD.value(), 0.7f, 1f),
				new Sfx.Cue(1_000, dev.zenith.core.Meow.mode() ? dev.zenith.core.Meow.SOUND : SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f),
				new Sfx.Cue(1_150, SoundEvents.NOTE_BLOCK_BELL.value(), 1.0f, 0.8f),
				new Sfx.Cue(1_300, SoundEvents.NOTE_BLOCK_BELL.value(), 1.26f, 0.8f),
				new Sfx.Cue(1_450, SoundEvents.NOTE_BLOCK_BELL.value(), 1.5f, 0.8f),
				new Sfx.Cue(1_600, SoundEvents.NOTE_BLOCK_CHIME.value(), 2.0f, 0.8f),
				new Sfx.Cue(1_700, SoundEvents.PLAYER_LEVELUP, 1.2f, 0.7f),
				new Sfx.Cue(2_400, SoundEvents.AMETHYST_CLUSTER_BREAK, 1.6f, 0.6f),
				new Sfx.Cue(3_300, SoundEvents.AMETHYST_CLUSTER_BREAK, 1.8f, 0.5f),
				new Sfx.Cue(5_600, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6f, 0.6f)));
		long boom = video ? 1_500 : 900;
		java.util.List<Sfx.Cue> rush = new java.util.ArrayList<>(List.of(
				new Sfx.Cue(boom, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1f, 1f),
				new Sfx.Cue(boom, SoundEvents.TOTEM_USE, 1.1f, 0.6f),
				new Sfx.Cue(boom + 60, SoundEvents.FIREWORK_ROCKET_BLAST, 1.2f, 1f),
				new Sfx.Cue(boom + 200, SoundEvents.PLAYER_LEVELUP, 1.0f, 0.8f),
				new Sfx.Cue(boom + 2_100, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1.1f, 0.9f),
				new Sfx.Cue(boom + 2_200, SoundEvents.PLAYER_LEVELUP, 1.3f, 0.7f)));
		for (int b = 0; b < 10; b++) {
			rush.add(new Sfx.Cue(boom + 120 + b * 420L, b % 2 == 0 ? SoundEvents.FIREWORK_ROCKET_BLAST : SoundEvents.FIREWORK_ROCKET_LARGE_BLAST_FAR, 0.9f + b * 0.04f, 0.8f));
			rush.add(new Sfx.Cue(boom + 520 + b * 420L, SoundEvents.FIREWORK_ROCKET_TWINKLE, 1f + (b % 3) * 0.1f, 0.6f));
		}
		for (int c = 0; c < 14; c++) rush.add(new Sfx.Cue(boom + 300 + c * 260L, SoundEvents.ARMOR_EQUIP_GOLD.value(), 1.2f + (c % 4) * 0.15f, 0.35f));
		rush.sort(java.util.Comparator.comparingLong(Sfx.Cue::at));
		RUSH.start(now, rush);
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null)
			mc.player.sendSystemMessage(Component.literal("§6§l✦ PIRATE TOKEN! §r§eYou found a §6§lPirate Token§r§e! §7(1 in " + String.format("%,d", odds()) + (Config.get().pirateBoost > 1 ? ", your " + Config.get().pirateBoost + "x boost: just for fun, it doesn't count" : "") + ")"));
	}

	public static void stop() {
		startedAt = -1;
		SFX.stop();
		RUSH.stop();
		if (playing != null) Minecraft.getInstance().getSoundManager().stop(playing);
		playing = null;
	}

	public static boolean showing() {
		return startedAt >= 0 && Util.getMillis() - startedAt < (video ? VIDEO.lengthMs() : LENGTH);
	}

	private static float clamp01(float v) {
		return Math.max(0f, Math.min(1f, v));
	}

	private static float outBack(float t) {
		float c1 = 1.70158f, c3 = c1 + 1;
		return 1 + c3 * (float) Math.pow(t - 1, 3) + c1 * (float) Math.pow(t - 1, 2);
	}

	private static float outCubic(float t) {
		return 1 - (float) Math.pow(1 - t, 3);
	}

	static void draw(GuiGraphicsExtractor g) {
		if (startedAt < 0) return;
		long now = Util.getMillis(), t = fixedT >= 0 ? fixedT : now - startedAt;
		if (fixedT < 0) {
			SFX.tick(now);
			RUSH.tick(now);
		}
		long len = video ? VIDEO.lengthMs() : LENGTH, boom = video ? 1_500 : 900;
		if (t >= len) {
			startedAt = -1;
			return;
		}
		// The whole screen shakes at the big moment.
		float[] shake = GoldRush.shake(t, boom);
		var pose0 = g.pose();
		pose0.pushMatrix();
		pose0.translate(shake[0], shake[1]);
		try {
			if (video) {
				int a = t > len - 500 ? Math.round(255 * (len - t) / 500f) : 255;
				VIDEO.draw(g, t, a, fixedT >= 0);
			} else drawn(g, t);
			GoldRush.draw(g, t, boom, len, odds());
		} finally {
			pose0.popMatrix();
		}
	}

	/** The drawn animation, when the video isn't there. */
	private static void drawn(GuiGraphicsExtractor g, long t) {
		Minecraft mc = Minecraft.getInstance();
		Font font = mc.font;
		int w = g.guiWidth(), h = g.guiHeight(), cx = w / 2, cy = h / 2 - 10;
		float out = t > LENGTH - 700 ? (LENGTH - t) / 700f : 1f;
		float in = clamp01(t / 350f);

		// The screen darkens to a deep sea blue, with a gold glow rising from the bottom.
		Draw.rect(g, 0, 0, w, h, Anim.withAlpha(0xFF06111F, 0.62f * in * out));
		for (int i = 0; i < 24; i++) {
			float k = i / 24f;
			Draw.rect(g, 0, h - Math.round(h * 0.5f * (k + 1) / 24f * 12), w, Math.max(1, h / 48), Anim.withAlpha(0xFFFFB320, 0.025f * (1 - k) * in * out));
		}

		// The beam the coin rides up in.
		if (t < 1_400) {
			float b = t < 900 ? clamp01(t / 300f) : 1 - (t - 900) / 500f;
			for (int i = -6; i <= 6; i++) {
				float a = (1 - Math.abs(i) / 7f) * 0.45f * b * out;
				Draw.rect(g, cx + i * 3 - 1, 0, 3, h, Anim.withAlpha(i == 0 ? 0xFFFFFFFF : 0xFFFFD34D, a));
			}
		}

		// The coin: flies up spinning fast from below, overshoots and settles, then turns slowly and shines.
		float rise = outBack(clamp01((t - 150) / 800f));
		int coinY = Math.round(h + 60 + (cy - (h + 60)) * rise);
		int radius = Math.round(Math.min(w, h) * 0.17f * (0.35f + 0.65f * outCubic(clamp01((t - 150) / 800f))));
		double spin = t < 950 ? t / 1000.0 * 26 : 950 / 1000.0 * 26 + (t - 950) / 1000.0 * 1.4;
		float face = (float) Math.cos(spin);

		// Rays turning behind the settled coin.
		if (t > 850) {
			float ra = clamp01((t - 850) / 400f) * out;
			double turn = t / 2600.0;
			for (int r = 0; r < 16; r++) {
				double a = turn + r * Math.PI * 2 / 16;
				int len = Math.round(radius * (r % 2 == 0 ? 3.1f : 2.3f));
				for (int d = radius + 4; d < len; d += 3) {
					float fall = 1 - (d - radius) / (float) (len - radius);
					int x = cx + (int) Math.round(Math.cos(a) * d), y = coinY + (int) Math.round(Math.sin(a) * d);
					int s = 2 + Math.round(fall * 3);
					Draw.rect(g, x - s / 2, y - s / 2, s, s, Anim.withAlpha(r % 2 == 0 ? 0xFFFFE27A : 0xFFFFB52E, 0.35f * fall * ra));
				}
			}
			// A soft halo.
			for (int k = 6; k >= 1; k--) {
				int rr = radius + k * 6;
				Draw.circle(g, cx, coinY, rr, Anim.withAlpha(0xFFFFC94A, 0.05f * ra));
			}
		}

		token(g, cx, coinY, radius, face, t, out);

		// A flash as it lands.
		if (t > 880 && t < 1_250) {
			float f = 1 - (t - 880) / 370f;
			Draw.rect(g, 0, 0, w, h, Anim.withAlpha(0xFFFFF2C2, 0.55f * f * f));
		}

		// Sparkles drifting up all over.
		if (t > 900) {
			float sa = clamp01((t - 900) / 300f) * out;
			for (float[] s : SPARKS) {
				float life = ((t - 900) / 2600f * s[1] + s[2]) % 1f;
				int x = Math.round(s[0] * w + (float) Math.sin((t / 400f) + s[2] * 9) * 6);
				int y = Math.round(h - life * (h + 20));
				float tw = (float) Math.abs(Math.sin(t / 120f + s[2] * 20));
				int sz = Math.round(s[3]);
				int col = Anim.withAlpha(tw > 0.7f ? 0xFFFFFFFF : 0xFFFFD34D, sa * (1 - life) * (0.4f + 0.6f * tw));
				Draw.rect(g, x, y, sz, sz, col);
				if (tw > 0.85f) {
					Draw.rect(g, x - 2, y + sz / 2, sz + 4, 1, col);
					Draw.rect(g, x + sz / 2, y - 2, 1, sz + 4, col);
				}
			}
		}

		// The words: a big gold title that pops in, and a line under it.
		if (t > 1_000) {
			float p = outBack(clamp01((t - 1_000) / 450f));
			float a = clamp01((t - 1_000) / 200f) * out;
			var pose = g.pose();
			int ty = coinY + radius + 18;
			pose.pushMatrix();
			pose.translate(cx, ty);
			float sc = 2.6f * p;
			pose.scale(sc, sc);
			String title = "PIRATE TOKEN!";
			int tw = font.width(title);
			Draw.text(g, font, title, -tw / 2 + 1, 1, Anim.withAlpha(0xFF5A2E00, a));
			// Gold shimmering across the letters.
			int x = -tw / 2;
			for (int i = 0; i < title.length(); i++) {
				String ch = title.substring(i, i + 1);
				float wave = (float) Math.sin(t / 180.0 - i * 0.55) * 0.5f + 0.5f;
				Draw.text(g, font, ch, x, 0, Anim.withAlpha(Anim.lerpColor(0xFFFFB300, 0xFFFFF6C8, wave), a));
				x += font.width(ch);
			}
			pose.popMatrix();
			float b = clamp01((t - 1_400) / 300f) * out;
			Draw.textCentered(g, font, "You found treasure!", cx, ty + 30, Anim.withAlpha(0xFFFFFFFF, b));
			Draw.textCentered(g, font, "1 in " + String.format("%,d", odds()), cx, ty + 42, Anim.withAlpha(0xFFFFD34D, b));
		}
	}

	/** The token picture, turned by {@code face} (squeezed edge-on, darker as it turns away), with a shine sweeping across now and then. */
	private static void token(GuiGraphicsExtractor g, int cx, int cy, int r, float face, long t, float out) {
		float squash = Math.max(0.06f, Math.abs(face));
		int size = Math.round(r * 2.5f), w = Math.max(2, Math.round(size * squash));
		float light = 0.55f + 0.45f * squash;
		int c = (int) (light * 255);
		int tint = Math.round(out * 255) << 24 | c << 16 | c << 8 | c;
		g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, TEXTURE, cx - w / 2, cy - size / 2, 0f, 0f, w, size, 256, 256, 256, 256, tint);
		if (t > 1_100) {
			float s = ((t - 1_100) % 1_800) / 600f;
			if (s < 1) {
				// A streak of light crossing the gem in the middle.
				int gr = Math.round(size * 0.24f * squash), sx = Math.round(cx - gr + s * gr * 2);
				for (int dy = -Math.round(size * 0.24f); dy <= Math.round(size * 0.24f); dy++) {
					float k = dy / (size * 0.24f);
					int half = Math.round((float) Math.sqrt(Math.max(0, 1 - k * k)) * gr);
					int x = sx + dy / 3;
					if (x > cx - half && x < cx + half - 2) Draw.rect(g, x, cy + dy, 2, 1, Anim.withAlpha(0xFFFFFFFF, 0.45f * out));
				}
			}
		}
	}

	/** The skull on the coin's face, as pixels (X dark, o light shine on the bone). */
	private static final String[] SKULL = {
			"...XXXXX...",
			"..XXXXXXX..",
			".XXXXXXXXX.",
			".XX..X..XX.",
			".XX..X..XX.",
			".XXXX.XXXX.",
			"..XXXXXXX..",
			"..X.X.X.X..",
			"...XXXXX...",
			"X.........X",
			".XX.....XX.",
			"...XX.XX...",
			".....X.....",
			"...XX.XX...",
			".XX.....XX.",
			"X.........X"};

	/** A gold coin, turned by {@code face} (1 facing you, 0 edge on), with a rim, shading, a skull and a moving shine. */
	private static void coin(GuiGraphicsExtractor g, int cx, int cy, int r, float face, long t, float out) {
		float squash = Math.max(0.08f, Math.abs(face));
		boolean back = face < 0;
		for (int dy = -r; dy <= r; dy++) {
			float k = dy / (float) r;
			int half = Math.round((float) Math.sqrt(Math.max(0, 1 - k * k)) * r * squash);
			// The edge of the coin, seen as it turns: a darker band to one side.
			int edge = Math.round((1 - squash) * r * 0.16f);
			if (edge > 0) Draw.rect(g, cx - half - (back ? 0 : edge), cy + dy, half * 2 + edge, 1, Anim.withAlpha(0xFF8A5A08, out));
			int rim = Math.max(1, Math.round(r * 0.12f * squash));
			Draw.rect(g, cx - half, cy + dy, half * 2, 1, Anim.withAlpha(0xFFC88A12, out));
			float inner = (float) Math.sqrt(Math.max(0, 1 - k * k * (r * r) / ((r - r * 0.12f) * (r - r * 0.12f))));
			int ih = Math.round(inner * (r - r * 0.12f) * squash);
			if (Math.abs(dy) < r - r * 0.12f) {
				// Lighter at the top, warmer at the bottom.
				int col = Anim.lerpColor(0xFFFFE680, 0xFFE9A21A, (k + 1) / 2);
				Draw.rect(g, cx - ih, cy + dy, ih * 2, 1, Anim.withAlpha(col, out));
				if (rim > 0 && Math.abs(dy) % 3 == 0 && ih > 2) {
					// Little notches round the rim.
					Draw.rect(g, cx - half, cy + dy, Math.max(1, half - ih), 1, Anim.withAlpha(0xFFFFD34D, out * 0.6f));
				}
			}
		}
		// The skull and crossbones, squeezed as the coin turns.
		if (squash > 0.25f) {
			int rows = SKULL.length, cols = SKULL[0].length();
			float px = r * 1.1f / rows;
			for (int y = 0; y < rows; y++)
				for (int x = 0; x < cols; x++) {
					if (SKULL[y].charAt(x) != 'X') continue;
					float fx = (x - cols / 2f) * px * squash * (back ? -1 : 1);
					float fy = (y - rows / 2f) * px;
					Draw.rect(g, Math.round(cx + fx), Math.round(cy + fy), Math.max(1, Math.round(px * squash) + 1), Math.round(px) + 1,
							Anim.withAlpha(0xFF6B3F05, out * Math.min(1f, (squash - 0.25f) * 3)));
				}
		}
		// A shine sweeping across now and then.
		if (t > 1_100) {
			float s = ((t - 1_100) % 1_800) / 600f;
			if (s < 1) {
				int sx = Math.round(cx - r * squash + s * r * 2 * squash);
				for (int dy = -r; dy <= r; dy++) {
					float k = dy / (float) r;
					int half = Math.round((float) Math.sqrt(Math.max(0, 1 - k * k)) * r * squash);
					int x = sx + dy / 2;
					if (x > cx - half && x < cx + half - 3) Draw.rect(g, x, cy + dy, 3, 1, Anim.withAlpha(0xFFFFFFFF, 0.55f * out));
				}
			}
		}
	}
}
