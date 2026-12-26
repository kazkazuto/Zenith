package dev.zenith.feature.fx;

import dev.zenith.Config;
import dev.zenith.feature.fx.GlowAtlas.Shape;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Every particle cosmetic, drawn fresh each frame onto a {@link Glow}. Nothing is stored or random: everything depends
 * only on the time, so an effect looks the same in the world and in the menu.
 */
public final class Effects {
	public enum Slot {
		HEAD("Head"), BACK("Back"), AURA("Aura");

		public final String label;

		Slot(String label) {
			this.label = label;
		}
	}

	/** {@code lift} is how far a head piece pushes the name tag up, in blocks, so both can be seen. */
	public record Style(String id, String name, Slot slot, int color, int color2, double lift) {
	}

	public static final List<Style> ALL = List.of(
			new Style("music", "Music", Slot.HEAD, 0x55E6FF, 0xC77DFF, 0.35),
			new Style("hearts", "Hearts", Slot.HEAD, 0xFF4D6D, 0xFF9EBB, 0.45),
			new Style("halo", "Halo", Slot.HEAD, 0xFFC52E, 0xFFF1B8, 0.45),
			new Style("crown", "Crown", Slot.HEAD, 0xFFB61E, 0xFF3B6B, 0.45),
			new Style("stars", "Constellation", Slot.HEAD, 0xFFE58A, 0x7FC8FF, 0.45),
			new Style("snow", "Snowfall", Slot.HEAD, 0xEAF6FF, 0x8FD0FF, 0.8),
			new Style("ufo", "Little UFO", Slot.HEAD, 0x9DB4C8, 0x6CFF7A, 0.8),
			new Style("galaxy", "Galaxy", Slot.HEAD, 0x8C7BFF, 0xFF8AD8, 0.75),
			new Style("horns", "Dragon horns", Slot.HEAD, 0x3B2A4D, 0xD05CFF, 0.3),
			new Style("thundercloud", "Thundercloud", Slot.HEAD, 0x6C7A99, 0x7FE3FF, 0.8),
			new Style("wizard", "Wizard hat", Slot.HEAD, 0x4B2FC9, 0xFFD25E, 0.75),
			new Style("soulfire", "Soul flames", Slot.HEAD, 0x1FA8FF, 0x9BFFF2, 0.5),
			new Style("summoning", "Summoning eyes", Slot.HEAD, 0x35E08A, 0xB45CFF, 0.8),
			new Style("planet", "Ringed planet", Slot.HEAD, 0xE8A35C, 0xFFE3B0, 0.8),
			new Style("blossom", "Blossom wreath", Slot.HEAD, 0xFF8FC7, 0x7FD66B, 0.3),
			new Style("seraph", "Seraph wings", Slot.BACK, 0xFFF6E3, 0xFFC04D, 0),
			new Style("dragonwings", "Dragon wings", Slot.BACK, 0x5A2AA8, 0xFF5CE1, 0),
			new Style("monarch", "Monarch wings", Slot.BACK, 0xFF8A1E, 0xFFD45E, 0),
			new Style("firebird", "Firebird wings", Slot.BACK, 0xFFC53D, 0xFF3B14, 0),
			new Style("crystalwings", "Crystal wings", Slot.BACK, 0x66E4FF, 0xB48CFF, 0),
			new Style("nebulawings", "Nebula wings", Slot.BACK, 0x7A4DFF, 0xFF6BC9, 0),
			new Style("starcape", "Starfield cape", Slot.BACK, 0x3A3FD6, 0xE7B8FF, 0),
			new Style("auroracape", "Aurora cape", Slot.BACK, 0x3DFFB0, 0x7A6BFF, 0),
			new Style("embercape", "Ember cape", Slot.BACK, 0xFF9A2E, 0xE0301E, 0),
			new Style("voidshroud", "Voidgloom shroud", Slot.BACK, 0x7B2CFF, 0xFF4FE0, 0),
			new Style("spiral", "Spiral galaxy", Slot.BACK, 0x7C8BFF, 0xFF7AD1, 0),
			new Style("blackhole", "Black hole", Slot.BACK, 0xFFB347, 0xFF5A2B, 0),
			new Style("solar", "Solar system", Slot.BACK, 0xFFC93C, 0x5FB4FF, 0),
			new Style("kanji", "Kanji seal", Slot.BACK, 0xF0283E, 0xFFD27A, 0),
			new Style("elements", "Five elements", Slot.BACK, 0xFFD98C, 0x8C7BFF, 0),
			new Style("orbit", "Orbiters", Slot.AURA, 0x66E0FF, 0xFF66C4, 0),
			new Style("helix", "Double helix", Slot.AURA, 0x7CFF8A, 0x39C8FF, 0),
			new Style("vortex", "Vortex", Slot.AURA, 0xB266FF, 0x5B3BFF, 0),
			new Style("storm", "Lightning storm", Slot.AURA, 0x6FC8FF, 0xC79BFF, 0),
			new Style("pulse", "Beat ring", Slot.AURA, 0x35E0FF, 0xFF4FD8, 0),
			new Style("lovestruck", "Heart ring", Slot.AURA, 0xFF4D6D, 0xFFB3C6, 0),
			new Style("melody", "Rising notes", Slot.AURA, 0xFFD23F, 0xFF66C4, 0),
			new Style("swords", "Spirit swords", Slot.AURA, 0x8FD8FF, 0xFFD86B, 0),
			new Style("coil", "Coiling dragon", Slot.AURA, 0x2FD6A3, 0xFFD25E, 0),
			new Style("asteroids", "Asteroid belt", Slot.AURA, 0x9C8F9E, 0xFFA45C, 0),
			new Style("petals", "Cherry blossoms", Slot.AURA, 0xFF9CCB, 0xFFE3F0, 0),
			new Style("tide", "Rising tide", Slot.AURA, 0x2F9BFF, 0x9FF4FF, 0),
			new Style("souls", "Restless souls", Slot.AURA, 0x59F0E0, 0xCFFFF8, 0),
			new Style("runes", "Rune wards", Slot.AURA, 0xFFB52E, 0xFF5AD0, 0),
			new Style("endcrystals", "End crystals", Slot.AURA, 0xFF6BE8, 0x9A5CFF, 0));

	/** Effects that were replaced, and what took their place. */
	public static final Map<String, String> REPLACED = Map.ofEntries(
			Map.entry("butterflies", "ufo"), Map.entry("dragon", "ufo"), Map.entry("raincloud", "galaxy"), Map.entry("fireflies", "storm"),
			Map.entry("frost", "swords"), Map.entry("angel", "seraph"), Map.entry("demon", "dragonwings"), Map.entry("fairy", "monarch"),
			Map.entry("phoenix", "firebird"), Map.entry("cape", "starcape"), Map.entry("comet", "solar"), Map.entry("portal", "elements"),
			Map.entry("clockwork", "solar"), Map.entry("seal", "kanji"), Map.entry("gyro", "solar"), Map.entry("lotus", "seraph"),
			Map.entry("crystals", "crystalwings"), Map.entry("moon", "kanji"), Map.entry("sunwheel", "firebird"),
			Map.entry("eclipse", "kanji"), Map.entry("wormhole", "elements"));

	/** The ones that hang like a cape. */
	private static final Set<String> CAPES = Set.of("starcape", "auroracape", "embercape", "voidshroud");

	private static final Set<String> WINGS = Set.of("seraph", "dragonwings", "monarch", "firebird", "crystalwings", "nebulawings");

	public static boolean cape(String id) {
		return CAPES.contains(id);
	}

	/** Capes and wings take the place of the cape you have on. */
	public static boolean hidesCape(String id) {
		return CAPES.contains(id) || WINGS.contains(id);
	}

	static final Shape[] RUNES = {Shape.RUNE1, Shape.RUNE2, Shape.RUNE3, Shape.RUNE4, Shape.RUNE5, Shape.RUNE6};
	static final double TAU = Math.PI * 2;

	private Effects() {
	}

	public static Style byId(String id) {
		String now = REPLACED.getOrDefault(id, id);
		for (Style s : ALL) if (s.id.equals(now)) return s;
		return null;
	}

	public static Style byId(Slot slot, String id) {
		Style s = byId(id);
		return s != null && s.slot == slot ? s : null;
	}

	/** Draws a style on someone whose eyes are {@code eye} blocks up. */
	public static void draw(Style style, Config.Fx fx, Glow g, double eye) {
		double size = fx.size / 100.0, lift = fx.height / 100.0;
		switch (style.slot) {
			case HEAD -> g.scale(0, eye + 0.2, 0, size, size, lift);
			case BACK -> g.scale(0, eye - 0.35, -0.4, size, size, lift);
			// A wider aura grows out more than up.
			case AURA -> g.scale(0, 0, 0, size, 1 + (size - 1) * 0.4, lift);
		}
		double top = eye + 0.25, mid = eye - 0.35;
		switch (style.id) {
			case "music" -> music(g, top);
			case "hearts" -> hearts(g, top);
			case "halo" -> halo(g, top + 0.28);
			case "crown" -> crown(g, top + 0.07);
			case "stars" -> stars(g, top);
			case "snow" -> snow(g, top);
			case "ufo" -> ufo(g, top);
			case "galaxy" -> galaxy(g, top + 0.5);
			case "horns" -> HeadEffects.horns(g, top);
			case "thundercloud" -> HeadEffects.thundercloud(g, top);
			case "wizard" -> HeadEffects.wizard(g, top);
			case "soulfire" -> HeadEffects.soulfire(g, top);
			case "summoning" -> HeadEffects.summoning(g, top);
			case "planet" -> HeadEffects.planet(g, top);
			case "blossom" -> HeadEffects.blossom(g, top);
			case "seraph" -> BackEffects.seraph(g, mid);
			case "dragonwings" -> BackEffects.dragonwings(g, mid);
			case "monarch" -> BackEffects.monarch(g, mid);
			case "firebird" -> BackEffects.firebird(g, mid);
			case "crystalwings" -> BackEffects.crystalwings(g, mid);
			case "nebulawings" -> BackEffects.nebulawings(g, mid);
			case "starcape" -> BackEffects.starcape(g, mid);
			case "auroracape" -> BackEffects.auroracape(g, mid);
			case "embercape" -> BackEffects.embercape(g, mid);
			case "voidshroud" -> BackEffects.voidshroud(g, mid);
			case "spiral" -> BackEffects.spiral(g, mid);
			case "blackhole" -> BackEffects.blackhole(g, mid);
			case "solar" -> BackEffects.solar(g, mid);
			case "kanji" -> SpiritEffects.kanji(g, mid);
			case "elements" -> SpiritEffects.elements(g, mid);
			case "orbit" -> orbit(g, eye);
			case "helix" -> helix(g, eye);
			case "vortex" -> vortex(g, eye);
			case "storm" -> storm(g, eye);
			case "pulse" -> pulse(g, eye);
			case "lovestruck" -> lovestruck(g, eye);
			case "melody" -> melody(g, eye);
			case "swords" -> swords(g, eye);
			case "coil" -> AuraEffects.coil(g, eye);
			case "asteroids" -> AuraEffects.asteroids(g, eye);
			case "petals" -> AuraEffects.petals(g, eye);
			case "tide" -> AuraEffects.tide(g, eye);
			case "souls" -> AuraEffects.souls(g, eye);
			case "runes" -> AuraEffects.runes(g, eye);
			case "endcrystals" -> AuraEffects.endcrystals(g, eye);
			default -> {
			}
		}
	}

	// ------------------------------------------------------------------ helpers

	static double frac(double v) {
		return v - Math.floor(v);
	}

	/** A number from 0 to 1 that is always the same for the same pair. */
	static double hash(int a, int b) {
		return frac(Math.sin(a * 127.1 + b * 311.7) * 43758.5453);
	}

	/** The width of a wisp: widest a little behind its front, drawn out to nothing at both ends. */
	static double drop(double s) {
		return Math.sin(Math.PI * Math.pow(s, 0.6));
	}

	/** In quickly, out slowly. */
	static double fade(double p) {
		return Math.min(1, Math.min(p * 5, (1 - p) * 3));
	}

	static double lerp(double a, double b, double f) {
		return a + (b - a) * f;
	}

	/** A narrow bright spot passing by: 1 where {@code v} is a whole turn, near 0 elsewhere. */
	static double glint(double v, double sharp) {
		return Math.pow(Math.max(0, Math.cos(v)), sharp);
	}

	static double[] v(double x, double y, double z) {
		return new double[]{x, y, z};
	}

	static Glow.Path ring(double r, double y, double from) {
		return s -> v(Math.cos(s * TAU + from) * r, y, Math.sin(s * TAU + from) * r);
	}

	/** A circle standing up behind the back. */
	private static Glow.Path wheel(double r, double mid, double depth, double from) {
		return s -> v(Math.cos(s * TAU + from) * r, mid + Math.sin(s * TAU + from) * r, -depth);
	}

	/** Little sparkles coming and going in a ring round the body. */
	static void sparkles(Glow g, int n, double inner, double outer, double low, double high, double size) {
		for (int i = 0; i < g.sparkles(n); i++) {
			double at = g.t * 0.6 + hash(i, 1), p = frac(at);
			int turn = (int) Math.floor(at);
			double a = hash(i, turn) * TAU, r = lerp(inner, outer, hash(turn, i)), shown = Math.sin(p * Math.PI);
			g.dot(Shape.SPARK, Math.cos(a) * r, lerp(low, high, hash(i + 7, turn)) + p * 0.12, Math.sin(a) * r,
					size * (0.5 + hash(i, 9) * 0.7) * shown, g.c(hash(i, 3), shown, 0.45), g.t * (i % 2 == 0 ? 0.8 : -0.8));
		}
	}

	/** The same, over a round patch behind the back. */
	static void sparklesBehind(Glow g, int n, double mid, double inner, double outer, double depth, double size) {
		for (int i = 0; i < g.sparkles(n); i++) {
			double at = g.t * 0.5 + hash(i, 1), p = frac(at);
			int turn = (int) Math.floor(at);
			double a = hash(i, turn) * TAU, r = lerp(inner, outer, Math.sqrt(hash(turn, i))), shown = Math.sin(p * Math.PI);
			g.dot(Shape.SPARK, Math.cos(a) * r, mid + Math.sin(a) * r + p * 0.15, -depth, size * (0.5 + hash(i, 9) * 0.7) * shown,
					g.c(hash(i, 3), shown, 0.45), g.t * (i % 2 == 0 ? 0.7 : -0.7));
		}
	}

	// ------------------------------------------------------------------ head

	private static void music(Glow g, double top) {
		double t = g.t, r = 0.56;
		// A stave of five lines rolling round the head like a wave.
		for (int line = 0; line < 5; line++) {
			int l = line;
			g.ribbon(56, true, s -> {
				double a = s * TAU, y = top + 0.02 + l * 0.05 + Math.sin(a * 2 + t * 1.8) * 0.06;
				return v(Math.cos(a + t * 0.45) * r, y, Math.sin(a + t * 0.45) * r);
			}, s -> 0.013, s -> g.c(l / 4.0, 0.8, 0.5 * glint(s * TAU - t * 1.6, 8)));
		}
		for (int i = 0; i < 9; i++) {
			double s = i / 9.0, a = s * TAU, hop = Math.pow(Math.abs(Math.sin(t * 2.4 + i * 1.9)), 3);
			double y = top + 0.1 + (i * 2 % 5) * 0.04 + Math.sin(a * 2 + t * 1.8) * 0.06 + hop * 0.07, b = a + t * 0.45;
			double mix = i % 3 / 2.0;
			g.shine(Math.cos(b) * r, y, Math.sin(b) * r, 0.36, g.c(mix, 0.28 + hop * 0.25));
			g.dot(i % 3 == 1 ? Shape.NOTES : Shape.NOTE, Math.cos(b) * (r + 0.02), y, Math.sin(b) * (r + 0.02), 0.2 + hop * 0.04, g.c(mix, 1, 0.25 + hop * 0.3),
					Math.sin(t * 2.4 + i) * 0.2);
		}
		sparkles(g, 9, 0.5, 0.7, top - 0.05, top + 0.45, 0.13);
	}

	private static void hearts(Glow g, double top) {
		double t = g.t;
		for (int i = 0; i < 3; i++) {
			double a = t * 1.1 + i * TAU / 3, y = top + 0.16 + Math.sin(t * 1.7 + i * 2) * 0.05, mix = i / 2.0;
			// Two quick beats, then a rest.
			double beat = Math.max(glint(t * 5, 14), 0.6 * glint(t * 5 - 1.3, 14));
			g.ribbon(22, false, s -> {
				double b = a - s * 1.7;
				return v(Math.cos(b) * 0.47, lerp(y, top + 0.16 + Math.sin(t * 1.7 + (b - t * 1.1) * 3) * 0.05, s), Math.sin(b) * 0.47);
			}, s -> 0.05 * (1 - s), s -> g.c(mix, (1 - s) * 0.75, 0.2));
			g.shine(Math.cos(a) * 0.47, y, Math.sin(a) * 0.47, 0.46 + beat * 0.16, g.c(mix, 0.34 + beat * 0.2));
			g.dot(Shape.HEART, Math.cos(a) * 0.47, y, Math.sin(a) * 0.47, 0.36 + beat * 0.06, g.c(mix, 1, 0.1 + beat * 0.15), Math.sin(t * 2 + i) * 0.12);
		}
		int rising = g.sparkles(12);
		for (int i = 0; i < rising; i++) {
			double at = t * 0.38 + (double) i / Math.max(1, rising), p = frac(at);
			int turn = (int) Math.floor(at);
			double a = hash(i, turn) * TAU, r = 0.12 + hash(turn, i) * 0.3;
			g.dot(Shape.HEART, Math.cos(a) * r + Math.sin(t * 2 + i) * 0.03, top - 0.02 + p * 0.72, Math.sin(a) * r, (0.07 + hash(i, 5) * 0.06) * Math.min(1, p * 4),
					g.c(hash(i, 7), fade(p), 0.1), Math.sin(t * 2.2 + i * 2) * 0.35);
		}
	}

	private static void halo(Glow g, double y0) {
		double t = g.t, y = y0 + Math.sin(t * 1.7) * 0.02, r = 0.33, thick = 0.032;
		java.util.function.UnaryOperator<double[]> tilt = p -> v(p[0], y + p[1] + p[2] * 0.3, p[2]);
		// A solid ring of polished gold, with light running round it.
		int around = g.pieces(40), tube = 8;
		for (int i = 0; i < around; i++) for (int k = 0; k < tube; k++) {
			double[][] p = new double[4][];
			int[] c = new int[4];
			for (int j = 0; j < 4; j++) {
				double a = TAU * (i + (j == 2 || j == 3 ? 1 : 0)) / around, b = TAU * (k + (j == 1 || j == 2 ? 1 : 0)) / tube;
				double nx = Math.cos(a) * Math.cos(b), ny = Math.sin(b), nz = Math.sin(a) * Math.cos(b);
				p[j] = tilt.apply(v(Math.cos(a) * r + nx * thick, ny * thick, Math.sin(a) * r + nz * thick));
				double run = glint(a - t * 1.9, 24) + glint(a - t * 1.9 + Math.PI, 24);
				c[j] = run > 0.05 ? g.c(0.15 + run * 0.85, 1, run * 0.8) : g.lit(0.12, 1, nx, ny, nz);
			}
			g.face(p[0], p[1], p[2], p[3], c[0], c[1], c[2], c[3]);
		}
		g.ribbon(48, true, s -> tilt.apply(ring(r, 0, 0).at(s)), s -> 0.05, s -> g.c(0.4, 0.35));
		g.ribbon(48, true, s -> tilt.apply(ring(0.43, 0, 0).at(s)), s -> 0.01, s -> g.c(1, 0.45 + 0.55 * glint(s * TAU * 3 + t, 4), 0.3));
		for (int i = 0; i < 24; i++) {
			double a = TAU * i / 24 - t * 0.25, len = (i % 3 == 0 ? 0.13 : 0.06) * (0.8 + 0.2 * Math.sin(t * 3 + i * 1.7));
			double[] from = tilt.apply(v(Math.cos(a) * 0.46, 0, Math.sin(a) * 0.46)), to = tilt.apply(v(Math.cos(a) * (0.46 + len), 0, Math.sin(a) * (0.46 + len)));
			g.line(from, to, 0.014, g.c(0.8, 0.95, 0.3), g.c(0.4, 0.15));
		}
		// Soft light falling from the ring onto the head.
		g.sheet(32, s -> tilt.apply(ring(r, 0, 0).at(s)), ring(0.25, y0 - 0.32, 0), s -> g.c(0.6, 0.2), s -> g.c(0.6, 0));
		for (int i = 0; i < g.sparkles(12); i++) {
			double at = t * 0.4 + hash(i, 1), p = frac(at);
			int turn = (int) Math.floor(at);
			double a = hash(i, turn) * TAU, q = 0.2 + hash(turn, i) * 0.2;
			g.dot(Shape.SPARK, Math.cos(a) * q, y - p * 0.42, Math.sin(a) * q, 0.09 * Math.sin(p * Math.PI), g.c(0.9, 1 - p * 0.5, 0.4), t + i);
		}
	}

	private static void crown(Glow g, double y0) {
		double t = g.t, spin = t * 0.35, y = y0 + Math.sin(t * 1.6) * 0.012, r = 0.3;
		int points = 8;
		java.util.function.DoubleUnaryOperator shine = a -> glint(a - t * 1.7, 30) * 0.85;
		// The band, flaring outward, with a rolled rim top and bottom.
		int n = 48;
		for (int i = 0; i < n; i++) {
			double a = TAU * i / n + spin, b = TAU * (i + 1) / n + spin;
			for (int wall = 0; wall < 2; wall++) {
				double in = wall == 0 ? 0 : 0.022, dark = wall == 0 ? 0 : -0.35;
				int ka = tone(g, a, dark, shine), kb = tone(g, b, dark, shine);
				g.face(on(a, r - in, y), on(a, r + 0.012 - in, y + 0.095), on(b, r + 0.012 - in, y + 0.095), on(b, r - in, y), ka, ka, kb, kb);
			}
			// The points: tall and short in turn, curving out at the tips.
			double sa = frac((double) i / n * points), sb = sa + (double) points / n;
			int which = i * points / n;
			double ha = peak(sa, which), hb = peak(sb, which);
			for (int wall = 0; wall < 2; wall++) {
				double in = wall == 0 ? 0 : 0.016, dark = wall == 0 ? 0.06 : -0.3;
				int ka = tone(g, a, dark, shine), kb = tone(g, b, dark, shine), ta = tone(g, a, dark + 0.18, shine), tb = tone(g, b, dark + 0.18, shine);
				g.face(on(a, r + 0.012 - in, y + 0.095), on(a, r + 0.012 + ha * 0.2 - in, y + 0.095 + ha), on(b, r + 0.012 + hb * 0.2 - in, y + 0.095 + hb),
						on(b, r + 0.012 - in, y + 0.095), ka, ta, tb, kb);
			}
		}
		for (double[] rim : new double[][]{{0, r + 0.006, 0.026}, {0.095, r + 0.018, 0.02}})
			g.ribbon(48, true, ring(rim[1], y + rim[0], 0), s -> rim[2], s -> g.c(0, 1, 0.3 + shine.applyAsDouble(s * TAU) * 0.7));
		// A bright edge along every point.
		g.ribbon(96, true, s -> {
			double h = peak(frac(s * points), (int) (s * points) % points);
			return on(s * TAU + spin, r + 0.013 + h * 0.2, y + 0.095 + h);
		}, s -> 0.013, s -> g.c(0, 0.95, 0.4));
		for (int i = 0; i < points; i++) {
			double a = TAU * (i + 0.5) / points + spin, h = i % 2 == 0 ? 0.2 : 0.13, tw = 0.5 + 0.5 * Math.sin(t * 2.6 + i * 1.7);
			double[] tip = on(a, r + 0.012 + h * 0.2, y + 0.115 + h);
			g.dot(Shape.ORB, tip[0], tip[1], tip[2], i % 2 == 0 ? 0.1 : 0.075, g.c(i % 2 == 0 ? 1 : 0, 1, 0.2 + tw * 0.2));
			// Gems set flat into the band.
			double[] at = on(a, r + 0.026, y + 0.047);
			double w = i % 2 == 0 ? 0.052 : 0.036;
			g.plane(Shape.GEM, at[0], at[1], at[2], -Math.sin(a) * w, 0, Math.cos(a) * w, 0, w, 0, g.c(i % 2 == 0 ? 1 : 0.6, 1, tw * 0.25));
			if (i % 2 == 0) g.dot(Shape.SPARK, at[0], at[1] + 0.02, at[2], 0.13 * Math.pow(tw, 6), g.c(1, 1, 0.8), t);
		}
		sparkles(g, 8, 0.32, 0.42, y, y + 0.35, 0.13);
	}

	static double[] on(double a, double r, double y) {
		return v(Math.cos(a) * r, y, Math.sin(a) * r);
	}

	private static int tone(Glow g, double a, double light, java.util.function.DoubleUnaryOperator shine) {
		return g.c(0, 1, light - 0.12 + 0.1 * Math.sin(a * 2) + shine.applyAsDouble(a));
	}

	/** How high a crown's point stands, partway across it. */
	private static double peak(double s, int which) {
		double from = Math.abs(Math.min(1, s) - 0.5) * 2;
		return (which % 2 == 0 ? 0.2 : 0.13) * Math.pow(1 - from, 1.35) + 0.012;
	}

	private static double[] starAt(int s, double t, double top) {
		double a = TAU * s / 12 + t * 0.25 + hash(s, 2) * 0.3, r = 0.42 + hash(s, 3) * 0.18;
		return v(Math.cos(a) * r, top + (s % 2) * 0.24 + hash(s, 4) * 0.2 + Math.sin(t * 1.2 + s) * 0.015, Math.sin(a) * r);
	}

	private static void stars(Glow g, double top) {
		double t = g.t;
		// Fine lines between the stars, with light travelling along them.
		for (int i = 0; i < 12; i++) {
			link(g, starAt(i, t, top), starAt((i + 1) % 12, t, top), i);
			if (i % 3 == 0) link(g, starAt(i, t, top), starAt((i + 2) % 12, t, top), i + 5);
		}
		for (int i = 0; i < 12; i++) {
			double[] p = starAt(i, t, top);
			double tw = 0.5 + 0.5 * Math.sin(t * 2.4 + i * 2.1), mix = i % 3 / 2.0;
			g.shine(p[0], p[1], p[2], 0.34 + tw * 0.12, g.c(mix, 0.35 + tw * 0.2));
			g.dot(Shape.SPARK, p[0], p[1], p[2], (i % 4 == 0 ? 0.26 : 0.17) + tw * 0.06, g.c(mix, 1, 0.55));
			g.dot(Shape.ORB, p[0], p[1], p[2], 0.05, g.c(mix, 1, 0.9));
		}
		// Star dust drifting inside the dome, and now and then a shooting star.
		for (int i = 0; i < g.sparkles(26); i++) {
			double a = hash(i, 1) * TAU + t * (0.1 + hash(i, 2) * 0.2), r = 0.25 + hash(i, 3) * 0.45, tw = 0.5 + 0.5 * Math.sin(t * 3 + i * 1.3);
			g.dot(Shape.ORB, Math.cos(a) * r, top - 0.02 + hash(i, 4) * 0.55, Math.sin(a) * r, 0.022 + hash(i, 5) * 0.014, g.c(hash(i, 6), 0.3 + tw * 0.6, 0.4));
		}
		double shot = t * 0.4, p = frac(shot) * 2.2;
		if (p < 1.25) {
			double from = hash((int) shot, 3) * TAU;
			g.ribbon(14, false, s -> {
				double q = Math.clamp(p - s * 0.3, 0, 1), a = from + q * 2;
				return v(Math.cos(a) * 0.62, top + 0.55 - q * 0.42, Math.sin(a) * 0.62);
			}, s -> 0.035 * (1 - s), s -> g.c(s, (1 - s) * Math.clamp((1.25 - p) * 4, 0, 1), 0.6));
		}
	}

	static void link(Glow g, double[] a, double[] b, int i) {
		g.ribbon(8, false, s -> v(lerp(a[0], b[0], s), lerp(a[1], b[1], s), lerp(a[2], b[2], s)), s -> 0.012,
				s -> g.c(s, 0.35 + 0.65 * glint(s * 2.5 - g.t * 1.6 + i, 10), 0.3));
	}

	private static void snow(Glow g, double top) {
		double t = g.t, y = top + 0.62;
		// A soft little cloud, layer on layer.
		for (int i = 0; i < 16; i++) {
			double a = hash(i, 1) * TAU + t * 0.07, r = Math.sqrt(hash(i, 2)) * 0.36, h = (1 - r / 0.4) * 0.13 * hash(i, 3);
			g.dot(Shape.PUFF, Math.cos(a) * r, y + h + Math.sin(t * 0.8 + i) * 0.01, Math.sin(a) * r * 0.8, 0.36 + hash(i, 4) * 0.16,
					g.c(0.15 + 0.5 * (1 - h / 0.13), 0.62, h * 2), (hash(i, 6) - 0.5) * 0.5);
		}
		int flakes = g.pieces(26);
		for (int i = 0; i < flakes; i++) {
			double at = t * (0.24 + hash(i, 8) * 0.1) + hash(i, 1), p = frac(at);
			int turn = (int) Math.floor(at);
			double a = hash(i, turn) * TAU, r = Math.sqrt(hash(turn, i)) * 0.62;
			boolean big = i % 3 == 0;
			g.dot(big ? Shape.SNOW : Shape.ORB, Math.cos(a) * r + Math.sin(t * 1.5 + i) * 0.05, y - 0.06 - p * 1.3, Math.sin(a) * r + Math.cos(t * 1.2 + i) * 0.04,
					big ? 0.13 + hash(i, 2) * 0.09 : 0.03 + hash(i, 2) * 0.025, g.c(hash(i, 9) * 0.7, fade(p), 0.25), t * (hash(i, 5) - 0.5) * 2.4);
		}
		sparkles(g, 10, 0.2, 0.65, top - 0.3, top + 0.55, 0.11);
	}

	private static void ufo(Glow g, double top) {
		double t = g.t, x = Math.sin(t * 0.8) * 0.09, z = Math.cos(t * 0.65) * 0.07, y = top + 0.5 + Math.sin(t * 1.9) * 0.03;
		double lean = Math.cos(t * 0.8) * 0.16, nod = Math.sin(t * 0.65) * 0.12;
		java.util.function.UnaryOperator<double[]> to = p -> v(x + p[0], y + p[1] + p[0] * lean + p[2] * nod, z + p[2]);
		g.lathe(28, new double[][]{{0.03, -0.085, 1, 1}, {0.13, -0.08, 0.7, 1}, {0.2, -0.055, 0, 1}, {0.36, -0.018, 0, 1}, {0.4, 0.004, 0, 1}, {0.37, 0.024, 0, 1}, {0.19, 0.075, 0, 1}, {0.165, 0.085, 0, 1}}, to);
		// A little pilot under a glass dome.
		double look = Math.sin(t * 0.7) * 0.04;
		double[] head = to.apply(v(look, 0.13, 0)), body = to.apply(v(look, 0.085, 0));
		g.dot(Shape.DISC, body[0], body[1], body[2], 0.075, g.c(1, 1, -0.25));
		g.dot(Shape.DISC, head[0], head[1], head[2], 0.095, g.c(1, 1, 0.1));
		g.lathe(24, new double[][]{{0.165, 0.085, 1, 0.3}, {0.155, 0.135, 1, 0.24}, {0.12, 0.185, 1, 0.26}, {0.065, 0.215, 1, 0.34}, {0, 0.225, 1, 0.45}}, to);
		g.ribbon(40, true, s -> to.apply(ring(0.4, 0.003, 0).at(s)), s -> 0.018, s -> g.c(0, 0.9, 0.45));
		g.ribbon(28, true, s -> to.apply(ring(0.168, 0.085, 0).at(s)), s -> 0.014, s -> g.c(1, 0.9, 0.2));
		for (int i = 0; i < 12; i++) {
			double a = TAU * i / 12 + t * 0.4, on = glint((i - t * 5) * TAU / 6, 3);
			double[] p = to.apply(v(Math.cos(a) * 0.375, -0.012, Math.sin(a) * 0.375));
			g.shine(p[0], p[1], p[2], 0.2, g.c(1, on * 0.6));
			g.dot(Shape.ORB, p[0], p[1], p[2], 0.055 + on * 0.02, g.c(1, 1, -0.4 + on));
		}
		// The beam: a cone of light with rings sinking through it.
		for (int layer = 0; layer < 2; layer++) {
			double wide = layer == 0 ? 0.34 : 0.22, from = layer == 0 ? 0.13 : 0.08, a0 = layer == 0 ? 0.3 : 0.38;
			g.sheet(28, s -> to.apply(ring(from, -0.08, 0).at(s)), ring(wide, top - 0.03, 0), s -> g.c(1, a0 + 0.08 * Math.sin(s * TAU * 5 + t * 3), 0.25), s -> g.c(1, 0.02));
		}
		for (int i = 0; i < 4; i++) {
			double p = frac(t * 0.55 + i / 4.0);
			g.ribbon(24, true, s -> {
				double[] a = to.apply(ring(0.13, -0.08, 0).at(s)), b = ring(0.32, top - 0.02, 0).at(s);
				return v(lerp(a[0], b[0], p), lerp(a[1], b[1], p), lerp(a[2], b[2], p));
			}, s -> 0.014, s -> g.c(1, fade(p) * 0.8, 0.35));
		}
		sparkles(g, 8, 0.45, 0.7, top + 0.15, top + 0.8, 0.12);
	}

	private static void galaxy(Glow g, double y0) {
		double t = g.t, y = y0 + Math.sin(t * 1.2) * 0.02;
		java.util.function.UnaryOperator<double[]> disk = p -> v(p[0], y + p[1] + p[2] * 0.32, p[2]);
		// Mist, then the arms, then the stars in them, then the bright middle.
		for (int i = 0; i < 14; i++) {
			double p = (i + 1) / 14.0, a = i * Math.PI + p * 5 + t * 0.5, r = 0.08 + p * 0.45;
			double[] q = disk.apply(v(Math.cos(a) * r, 0, Math.sin(a) * r));
			g.shine(q[0], q[1], q[2], 0.42, g.c(p, 0.2));
		}
		for (int arm = 0; arm < 4; arm++) {
			double from = arm * TAU / 4, main = arm % 2 == 0 ? 1 : 0.55;
			g.ribbon(30, false, s -> {
				double a = from + s * 4.4 + t * 0.5, r = 0.05 + s * 0.55;
				return disk.apply(v(Math.cos(a) * r, 0, Math.sin(a) * r));
			}, s -> 0.06 * main * (1 - s * 0.7), s -> g.c(s, main * 0.75 * (1 - s) * Math.min(1, s * 8 + 0.3), Math.max(0, 0.5 - s)));
		}
		for (int i = 0; i < g.pieces(110); i++) {
			double p = Math.sqrt(hash(i, 1)), a = (i % 4) * TAU / 4 + p * 4.4 + t * 0.5 + (hash(i, 2) - 0.5) * 0.65, r = 0.05 + p * 0.57;
			double[] q = disk.apply(v(Math.cos(a) * r, (hash(i, 3) - 0.5) * 0.07 * (1.2 - p), Math.sin(a) * r));
			double tw = 0.55 + 0.45 * Math.sin(t * 3 + i * 1.7);
			if (i % 13 == 0) g.dot(Shape.SPARK, q[0], q[1], q[2], 0.1 + tw * 0.04, g.c(p, 1, 0.6));
			else g.dot(Shape.ORB, q[0], q[1], q[2], 0.018 + hash(i, 4) * 0.022, g.c(p, tw * (1 - p * 0.3), 0.5 - p * 0.3));
		}
		g.shine(0, y, 0, 0.6, g.c(0.2, 0.75, 0.25));
		g.dot(Shape.GLOW, 0, y, 0, 0.3, g.c(0, 1, 0.75));
		g.dot(Shape.SPARK, 0, y, 0, 0.34 + 0.03 * Math.sin(t * 2.5), g.c(0, 1, 0.9));
		for (int i = 0; i < 2; i++) {
			double a = -t * (i == 0 ? 0.55 : 0.4) + i * Math.PI, r = i == 0 ? 0.7 : 0.82, size = i == 0 ? 0.075 : 0.055, h = i == 0 ? 0.06 : -0.05;
			double[] p = disk.apply(v(Math.cos(a) * r, h, Math.sin(a) * r));
			int which = i;
			g.lathe(14, ball(size, which, 1), q -> v(p[0] + q[0], p[1] + q[1], p[2] + q[2]));
			g.ribbon(24, true, s -> v(p[0] + Math.cos(s * TAU) * size * 1.9, p[1] + Math.sin(s * TAU) * size * 0.55, p[2] + Math.sin(s * TAU) * size * 1.8), s -> 0.014, s -> g.c(1 - which, 0.9, 0.35));
		}
		sparkles(g, 8, 0.3, 0.8, y - 0.2, y + 0.25, 0.12);
	}

	/** A ball for the lathe. */
	static double[][] ball(double r, double mix, double alpha) {
		double[][] out = new double[8][];
		for (int i = 0; i < 8; i++) {
			double a = Math.PI * i / 7 - Math.PI / 2;
			out[i] = new double[]{Math.cos(a) * r, Math.sin(a) * r, mix, alpha};
		}
		return out;
	}

	/** A six-sided crystal pointing along {@code lean} from upright, turning about its own length. */
	static void shard(Glow g, double x, double y, double z, double lean, double length, double wide, double turn, double mix) {
		double[] tip = place(x, y, z, lean, 0, length * 0.55, 0), foot = place(x, y, z, lean, 0, -length * 0.45, 0);
		for (int i = 0; i < 6; i++) {
			double a = TAU * i / 6 + turn, b = TAU * (i + 1) / 6 + turn, w = wide / 2, low = wide * 0.32;
			double[] ua = place(x, y, z, lean, Math.cos(a) * w, length * 0.24, Math.sin(a) * w), ub = place(x, y, z, lean, Math.cos(b) * w, length * 0.24, Math.sin(b) * w);
			double[] la = place(x, y, z, lean, Math.cos(a) * low, -length * 0.3, Math.sin(a) * low), lb = place(x, y, z, lean, Math.cos(b) * low, -length * 0.3, Math.sin(b) * low);
			g.solid(ua, tip, tip, ub, mix, 0.88);
			g.solid(la, ua, ub, lb, mix, 0.72);
			g.solid(foot, la, lb, foot, Math.min(1, mix + 0.25), 0.88);
			int edge = g.c(mix, 0.85, 0.6);
			g.line(ua, tip, 0.01, edge, g.c(mix, 1, 0.9));
			g.line(ua, ub, 0.008, edge, edge);
			g.line(la, ua, 0.008, g.c(mix, 0.5, 0.3), edge);
		}
	}

	static double[] place(double x, double y, double z, double lean, double a, double along, double b) {
		return v(x + Math.sin(lean) * along + Math.cos(lean) * a, y + Math.cos(lean) * along - Math.sin(lean) * a, z + b);
	}

	// ------------------------------------------------------------------ aura

	private static double[] ringAt(double a, double lean, double tilt, double r, double height) {
		double x = Math.cos(a) * r, z = Math.sin(a) * r * Math.cos(tilt), y = Math.sin(a) * r * Math.sin(tilt);
		return v(x * Math.cos(lean) - z * Math.sin(lean), height + y, x * Math.sin(lean) + z * Math.cos(lean));
	}

	private static void orbit(Glow g, double eye) {
		double t = g.t, h = eye * 0.6;
		for (int who = 0; who < 3; who++) {
			double lean = who * TAU / 3 + t * 0.18, a = t * 1.9 + who * TAU / 3, mix = who / 2.0, tilt = 0.55;
			int k = who;
			g.ribbon(64, true, s -> ringAt(s * TAU, lean, tilt, 0.86, h), s -> 0.007, s -> g.c(mix, 0.3));
			// A long tail that thins away behind a small world with a ring of its own.
			g.ribbon(44, false, s -> ringAt(a - s * 2.7, lean, tilt, 0.86, h), s -> 0.1 * Math.pow(1 - s, 1.4), s -> g.c(mix, Math.pow(1 - s, 1.2), 0.55 * (1 - s) * (1 - s)));
			double[] p = ringAt(a, lean, tilt, 0.86, h);
			g.shine(p[0], p[1], p[2], 0.62, g.c(mix, 0.6));
			g.lathe(16, ball(0.085, mix, 1), q -> v(p[0] + q[0], p[1] + q[1], p[2] + q[2]));
			g.ribbon(24, true, s -> {
				double b = s * TAU + t * 2;
				return v(p[0] + Math.cos(b) * 0.155, p[1] + Math.sin(b + k) * 0.05, p[2] + Math.sin(b) * 0.155);
			}, s -> 0.018, s -> g.c(1 - mix, 0.95, 0.35));
			double b = t * 4 + who;
			g.dot(Shape.ORB, p[0] + Math.cos(b) * 0.19, p[1] + Math.sin(b) * 0.09, p[2] + Math.sin(b) * 0.19, 0.045, g.c(1 - mix, 1, 0.6));
			for (int i = 0; i < g.sparkles(7); i++) {
				double q = frac(hash(i, who) + t * 0.5), back = q * 2.4;
				double[] at = ringAt(a - 0.2 - back, lean, tilt, 0.86 + (hash(i, 4) - 0.5) * 0.16, h + (hash(i, 6) - 0.5) * 0.12);
				g.dot(Shape.SPARK, at[0], at[1], at[2], 0.11 * (1 - q), g.c(mix, fade(q), 0.5), t + i);
			}
		}
		sparkles(g, 8, 0.7, 1, 0.2, eye + 0.2, 0.12);
	}

	private static void helix(Glow g, double eye) {
		double t = g.t, tall = eye + 0.42, turns = 1.6, r = 0.64;
		for (int strand = 0; strand < 2; strand++) {
			int k = strand;
			g.ribbon(64, false, s -> {
				double a = s * TAU * turns + t * 1.1 + k * Math.PI;
				return v(Math.cos(a) * r, 0.04 + s * tall, Math.sin(a) * r);
			}, s -> 0.052, s -> g.c(k, ends(s) * 0.95, 0.65 * glint(s * 9 - t * 2.4 + k * 2, 10)));
		}
		for (int i = 0; i < 18; i++) {
			double s = frac(i / 18.0 + t * 0.045), a = s * TAU * turns + t * 1.1, y = 0.04 + s * tall, on = ends(s);
			double x = Math.cos(a) * r, z = Math.sin(a) * r;
			// Each rung is two halves that meet at a bead.
			g.line(v(x, y, z), v(x * 0.06, y, z * 0.06), 0.016, g.c(0, on * 0.85, 0.2), g.c(0.25, on * 0.75));
			g.line(v(-x, y, -z), v(-x * 0.06, y, -z * 0.06), 0.016, g.c(1, on * 0.85, 0.2), g.c(0.75, on * 0.75));
			double beat = glint(s * 9 - t * 2.4, 6);
			g.dot(Shape.ORB, x, y, z, 0.12 + beat * 0.03, g.c(0, on, 0.25 + beat * 0.5));
			g.dot(Shape.ORB, -x, y, -z, 0.12 + beat * 0.03, g.c(1, on, 0.25 + beat * 0.5));
			g.dot(Shape.ORB, 0, y, 0, 0.055, g.c(0.5, on, 0.4));
		}
		g.ribbon(48, true, ring(r, 0.05, 0), s -> 0.02, s -> g.c(0.5, 0.45, 0.6 * glint(s * TAU * 2 - t * 3, 8)));
		sparkles(g, 12, 0.6, 0.85, 0.1, tall, 0.12);
	}

	/** Fades both ends of something that runs from the feet to over the head. */
	static double ends(double s) {
		return Math.clamp(Math.min(s, 1 - s) * 7, 0, 1);
	}

	private static void vortex(Glow g, double eye) {
		double t = g.t, tall = eye + 0.45;
		for (int i = 0; i < 9; i++) {
			// Bands of wind of different heights and lengths, wider toward the top.
			double at = t * 0.22 + i / 9.0, p = frac(at), y = p * tall, r = 0.36 + p * 0.62, mix = i % 3 / 2.0, on = fade(p);
			double a = t * (3 - p) + i * 2.4, len = 2.2 + hash(i, 1) * 1.6;
			g.ribbon(34, false, s -> {
				double q = r - s * 0.05;
				return v(Math.cos(a - s * len) * q, 0.05 + y - s * 0.16, Math.sin(a - s * len) * q);
			}, s -> 0.09 * Math.sin(Math.pow(1 - s, 1.6) * Math.PI) + 0.004, s -> g.c(mix, on * Math.pow(1 - s, 0.8) * 0.9, 0.45 * (1 - s)));
		}
		for (int k = 0; k < 3; k++) {
			int arm = k;
			double from = t * 2.3 + k * TAU / 3;
			g.ribbon(48, false, s -> {
				double r = 0.32 + s * 0.66, a = from + s * 7;
				return v(Math.cos(a) * r, 0.05 + s * tall, Math.sin(a) * r);
			}, s -> 0.026, s -> g.c(arm / 2.0, ends(s) * 0.7, 0.3 * glint(s * 8 - t * 4, 6)));
			// Swirl on the ground.
			g.ribbon(26, false, s -> {
				double r = 0.9 - s * 0.62, a = from + s * 3.4;
				return v(Math.cos(a) * r, 0.03, Math.sin(a) * r);
			}, s -> 0.07 * Math.sin(s * Math.PI), s -> g.c(1, Math.sin(s * Math.PI) * 0.75, 0.15));
		}
		for (int i = 0; i < g.sparkles(16); i++) {
			double p = frac(hash(i, 1) + t * 0.2), a = hash(i, 2) * TAU + t * 3, r = 0.42 + p * 0.62, x = Math.cos(a) * r, y = 0.08 + p * tall, z = Math.sin(a) * r;
			if (i % 3 == 0 && g.pieces(10) > 6) shard(g, x, y, z, t * 2 + i, 0.13 * Math.min(1, fade(p)), 0.055, t * 3 + i, hash(i, 4));
			else g.dot(Shape.SPARK, x, y, z, 0.11, g.c(hash(i, 4), fade(p), 0.4), t * 2 + i);
		}
		g.shine(0, 0.1, 0, 1.3, g.c(1, 0.25));
	}

	private static double[] boltAt(int bolt, int strike, int step, double eye) {
		double a = hash(bolt, strike) * TAU + bolt * TAU / 5, p = step / 9.0, jag = step == 0 ? 0.02 : 0.24, r = 0.55 + 0.35 * hash(strike + 3, bolt);
		return v(Math.cos(a) * r + (hash(strike * 13 + step, bolt) - 0.5) * jag, 0.05 + p * (eye + 0.4), Math.sin(a) * r + (hash(bolt, strike * 17 + step) - 0.5) * jag);
	}

	static double[] along(double[][] p, double s) {
		double at = s * (p.length - 1);
		int i = Math.min(p.length - 2, (int) at);
		return v(lerp(p[i][0], p[i + 1][0], at - i), lerp(p[i][1], p[i + 1][1], at - i), lerp(p[i][2], p[i + 1][2], at - i));
	}

	private static void storm(Glow g, double eye) {
		double t = g.t;
		for (int bolt = 0; bolt < 5; bolt++) {
			double at = t * 1.7 + bolt * 0.41, age = frac(at);
			int strike = (int) Math.floor(at);
			// A flash, a flicker, then gone until the next one.
			double on = age < 0.42 ? (1 - age / 0.42) * (0.7 + 0.3 * Math.sin(age * 90)) : 0;
			if (on <= 0.02) continue;
			double[][] p = new double[10][];
			for (int i = 0; i < 10; i++) p[i] = boltAt(bolt, strike, i, eye);
			double mix = hash(bolt, 3);
			g.ribbon(27, false, s -> along(p, s), s -> 0.05 * (1.15 - s * 0.6), s -> g.c(mix, on, 0.72));
			for (int b = 0; b < 3; b++) {
				double[] from = p[2 + b * 2];
				double[][] q = new double[4][];
				for (int i = 0; i < 4; i++)
					q[i] = v(from[0] + (hash(strike + b, bolt * 9 + i) - 0.5) * 0.24 * i, from[1] + i * 0.07 * (hash(b, strike) - 0.2), from[2] + (hash(bolt * 5 + i, strike + b) - 0.5) * 0.24 * i);
				g.ribbon(9, false, s -> along(q, s), s -> 0.026 * (1 - s * 0.8), s -> g.c(1 - mix, on * (1 - s * 0.6), 0.5));
			}
			g.shine(p[0][0], 0.08, p[0][2], 0.7, g.c(mix, on * 0.8, 0.3));
			g.ribbon(24, true, s -> v(p[0][0] + Math.cos(s * TAU) * age * 0.6, 0.04, p[0][2] + Math.sin(s * TAU) * age * 0.6), s -> 0.02, s -> g.c(mix, on * 0.7, 0.3));
		}
		// A crackling ring on the ground and charged balls that arc to each other.
		for (int layer = 0; layer < 2; layer++) {
			int k = layer, tick = (int) Math.floor(t * 14) + layer * 7;
			g.ribbon(60, true, s -> {
				int i = (int) Math.round(s * 60) % 60;
				double r = 0.86 + (hash(i, tick) - 0.5) * 0.09, a = s * TAU;
				return v(Math.cos(a) * r, 0.05 + hash(tick, i) * 0.05, Math.sin(a) * r);
			}, s -> 0.022, s -> g.c(k, 0.75, 0.45));
		}
		for (int i = 0; i < 6; i++) {
			double a = t * 1.4 + TAU * i / 6, y = eye * 0.6 + Math.sin(t * 2.2 + i * 2) * 0.35, x = Math.cos(a) * 0.84, z = Math.sin(a) * 0.84, mix = i % 2;
			g.shine(x, y, z, 0.42, g.c(mix, 0.55));
			g.dot(Shape.ORB, x, y, z, 0.15, g.c(mix, 1, 0.55));
			int tick = (int) Math.floor(t * 11) + i;
			if (hash(tick, i) > 0.55) {
				double b = a + TAU / 6, y2 = eye * 0.6 + Math.sin(t * 2.2 + (i + 1) * 2) * 0.35;
				g.ribbon(9, false, s -> {
					int q = (int) Math.round(s * 9);
					double jag = Math.sin(s * Math.PI) * 0.16, m = lerp(a, b, s);
					return v(Math.cos(m) * 0.84 + (hash(tick, q) - 0.5) * jag, lerp(y, y2, s) + (hash(q, tick) - 0.5) * jag, Math.sin(m) * 0.84);
				}, s -> 0.02, s -> g.c(s, 0.9, 0.65));
			}
		}
		sparkles(g, 14, 0.65, 1, 0.05, eye, 0.13);
	}

	private static void pulse(Glow g, double eye) {
		double t = g.t, beat = frac(t * 1.8), kick = Math.pow(1 - beat, 3), r = 0.95;
		int bars = 32;
		for (int i = 0; i < bars; i++) {
			int m = i < bars / 2 ? i : bars - 1 - i;
			double wave = Math.abs(Math.sin(m * 0.75 + t * 2.6) * Math.sin(m * 0.31 - t * 3.9)), h = 0.05 + wave * 0.42 + kick * 0.16 * (0.4 + hash(m, 2));
			double a = TAU * i / bars + t * 0.2, half = TAU / bars * 0.34, low = 0.06, d = 0.03;
			double[] p = on(a - half, r + d, low), q = on(a + half, r + d, low), pi = on(a - half, r - d, low), qi = on(a + half, r - d, low);
			int foot = g.c(0, 0.85, -0.1), side = g.c(0, 0.85, -0.3), head = g.c(h / 0.6, 0.95, 0.1), edge = g.c(h / 0.6, 0.95, -0.15), lid = g.c(h / 0.6, 1, 0.6);
			g.face(p, up(p, h), up(q, h), q, foot, head, head, foot);
			g.face(pi, up(pi, h), up(qi, h), qi, side, edge, edge, side);
			g.face(p, up(p, h), up(pi, h), pi, side, edge, edge, side);
			g.face(q, up(q, h), up(qi, h), qi, side, edge, edge, side);
			g.face(up(p, h), up(pi, h), up(qi, h), up(q, h), lid, lid, lid, lid);
			// A cap that hangs in the air a moment.
			double cap = low + h + 0.045 + 0.03 * Math.sin(t * 5 + m);
			g.line(on(a - half, r, cap), on(a + half, r, cap), 0.028, g.c(1, 1, 0.4), g.c(1, 1, 0.4));
		}
		g.ribbon(64, true, ring(r - 0.08, 0.05, 0), s -> 0.022, s -> g.c(0, 0.9, 0.3));
		g.ribbon(64, true, ring(r + 0.08, 0.05, 0), s -> 0.022, s -> g.c(0.4, 0.9, 0.3));
		for (int i = 0; i < 2; i++) {
			double p = frac(t * 0.9 + i * 0.5), q = 1.05 + p * 0.7;
			g.ribbon(64, true, ring(q, 0.04, 0), s -> 0.06 * (1 - p), s -> g.c(p, (1 - p) * 0.85, 0.35 * (1 - p)));
			g.sheet(48, ring(q, 0.03, 0), ring(q - 0.22 * (1 - p), 0.03, 0), s -> g.c(p, (1 - p) * 0.35), s -> g.c(p, 0));
		}
		for (int i = 0; i < 6; i++) {
			double at = t * 0.3 + i / 6.0, p = frac(at), a = hash(i, (int) Math.floor(at)) * TAU, x = Math.cos(a) * 1.02, z = Math.sin(a) * 1.02;
			g.shine(x, 0.5 + p * eye * 0.75, z, 0.36, g.c(i % 2, fade(p) * 0.35));
			g.dot(i % 2 == 0 ? Shape.NOTE : Shape.NOTES, x, 0.5 + p * eye * 0.75, z, 0.2 + kick * 0.04, g.c(i % 2, fade(p), 0.2 + kick * 0.3), Math.sin(t * 2 + i) * 0.25);
		}
		sparkles(g, 8, 0.9, 1.15, 0.2, eye, 0.12);
	}

	static double[] up(double[] p, double h) {
		return v(p[0], p[1] + h, p[2]);
	}

	private static void lovestruck(Glow g, double eye) {
		double t = g.t, y = eye * 0.62, r = 0.82;
		// Two silk ribbons weaving round each other, with hearts riding where they cross.
		for (int k = 0; k < 2; k++) {
			int which = k;
			java.util.function.DoubleFunction<Glow.Path> edge = h -> s -> {
				double a = s * TAU - t * 0.6, w = s * TAU * 4 + which * Math.PI + t * 0.9;
				return v(Math.cos(a) * (r + Math.cos(w) * 0.03), y + Math.sin(w) * 0.09 + h * 0.03, Math.sin(a) * (r + Math.cos(w) * 0.03));
			};
			g.sheet(72, edge.apply(-1), edge.apply(1), s -> g.c(which, 0.75, -0.15 + 0.2 * Math.sin(s * TAU * 4 + t)), s -> g.c(which, 0.75, 0.1 + 0.25 * Math.sin(s * TAU * 4 + t)));
			g.ribbon(72, true, edge.apply(1), s -> 0.012, s -> g.c(which, 0.95, 0.45));
		}
		for (int i = 0; i < 8; i++) {
			double a = TAU * i / 8 - t * 0.6, beat = Math.max(glint(t * 4.4 - i * 0.2, 14), 0.6 * glint(t * 4.4 - 1.3 - i * 0.2, 14)), h = y + Math.sin(t * 1.8 + i * 1.6) * 0.06;
			boolean big = i % 2 == 0;
			g.shine(Math.cos(a) * r, h, Math.sin(a) * r, big ? 0.6 : 0.4, g.c(i % 2, 0.38 + beat * 0.25));
			g.dot(Shape.HEART, Math.cos(a) * (r + 0.05), h, Math.sin(a) * (r + 0.05), (big ? 0.32 : 0.2) + beat * 0.05, g.c(i % 2, 1, beat * 0.15), Math.sin(t * 1.6 + i) * 0.15);
		}
		for (int i = 0; i < g.sparkles(18); i++) {
			double at = t * 0.32 + hash(i, 1), p = frac(at);
			int turn = (int) Math.floor(at);
			double a = hash(i, turn) * TAU, q = 0.55 + hash(turn, i) * 0.45;
			g.dot(i % 3 == 0 ? Shape.SPARK : Shape.HEART, Math.cos(a) * q + Math.sin(t + i) * 0.04, 0.15 + p * (eye + 0.2), Math.sin(a) * q, (0.07 + hash(i, 4) * 0.06) * Math.sin(p * Math.PI),
					g.c(hash(i, 2), fade(p), 0.2), Math.sin(t * 2 + i) * 0.3);
		}
	}

	private static void melody(Glow g, double eye) {
		double t = g.t, tall = eye + 0.1, r = 0.76, turns = 1.15;
		for (int k = 0; k < 2; k++) {
			int which = k;
			// A stave winding up from the feet, five lines on a faint sheet.
			java.util.function.DoubleFunction<Glow.Path> line = h -> s -> {
				double a = s * TAU * turns + t * 0.45 + which * Math.PI;
				return v(Math.cos(a) * r, 0.06 + s * tall + h + Math.sin(s * 9 - t * 2) * 0.025, Math.sin(a) * r);
			};
			g.sheet(48, line.apply(0), line.apply(0.2), s -> g.c(which, ends(s) * 0.12), s -> g.c(which, ends(s) * 0.12));
			for (int i = 0; i < 5; i++) {
				double h = i * 0.05;
				g.ribbon(52, false, line.apply(h), s -> 0.011, s -> g.c(which, ends(s) * 0.85, 0.2 + 0.6 * glint(s * 8 - t * 2, 12)));
			}
			for (int i = 0; i < 8; i++) {
				double s = frac(i / 8.0 + t * 0.07), on = ends(s), h = (i * 3 % 5) * 0.05, hop = glint(s * 8 - t * 2, 8);
				double[] p = line.apply(h + 0.05).at(s);
				g.shine(p[0], p[1], p[2], 0.38, g.c(which, on * (0.3 + hop * 0.35)));
				g.dot(i % 3 == 1 ? Shape.NOTES : Shape.NOTE, p[0] * 1.03, p[1], p[2] * 1.03, 0.23 + hop * 0.05, g.c(which, on, 0.25 + hop * 0.45), Math.sin(t * 2 + i) * 0.12);
			}
		}
		sparkles(g, 12, 0.7, 0.95, 0.1, eye + 0.3, 0.12);
	}

	/** A sword standing on its point, its flat side facing outward. */
	private static void sword(Glow g, double a, double r, double y, double tilt, double shine) {
		java.util.function.UnaryOperator<double[]> to = p -> {
			double x = p[0] * Math.cos(tilt) - p[1] * Math.sin(tilt), h = p[0] * Math.sin(tilt) + p[1] * Math.cos(tilt), out = r + p[2];
			return v(Math.cos(a) * out - Math.sin(a) * x, y + h, Math.sin(a) * out + Math.cos(a) * x);
		};
		double w = 0.048, thick = 0.018, top = 0.14, shoulder = -0.36, point = -0.5;
		for (int out = -1; out <= 1; out += 2) for (int side = -1; side <= 1; side += 2) {
			double light = out * side > 0 ? 0.35 : -0.05;
			int hilt = g.c(0, 0.95, light + 0.1), end = g.c(0, 0.95, light + 0.25 + shine * 0.4);
			double[] ridgeTop = to.apply(v(0, top, out * thick)), ridge = to.apply(v(0, shoulder, out * thick)), tip = to.apply(v(0, point, 0));
			double[] edgeTop = to.apply(v(side * w, top, 0)), edge = to.apply(v(side * w * 0.86, shoulder, 0));
			g.face(ridgeTop, ridge, edge, edgeTop, hilt, end, end, hilt);
			g.face(ridge, tip, tip, edge, end, end, end, end);
		}
		for (int side = -1; side <= 1; side += 2) {
			int k = side;
			double[][] p = {to.apply(v(k * w, top, 0)), to.apply(v(k * w * 0.86, shoulder, 0)), to.apply(v(0, point, 0))};
			g.ribbon(8, false, s -> along(p, s), s -> 0.012, s -> g.c(0, 1, 0.65));
		}
		// Guard, grip and pommel.
		box(g, to, 0, top + 0.015, 0.125, 0.02, 0.03, 1);
		box(g, to, 0.125, top + 0.032, 0.02, 0.03, 0.024, 1);
		box(g, to, -0.125, top + 0.032, 0.02, 0.03, 0.024, 1);
		box(g, to, 0, top + 0.09, 0.02, 0.06, 0.02, 0.5);
		double[] gem = to.apply(v(0, top + 0.17, 0)), heart = to.apply(v(0, top + 0.015, 0.034));
		g.dot(Shape.GEM, gem[0], gem[1], gem[2], 0.09, g.c(1, 1, 0.2));
		g.dot(Shape.ORB, heart[0], heart[1], heart[2], 0.05, g.c(0, 1, 0.5));
	}

	static void box(Glow g, java.util.function.UnaryOperator<double[]> to, double x, double y, double w, double h, double d, double mix) {
		double[][] p = new double[8][];
		for (int i = 0; i < 8; i++) p[i] = to.apply(v(x + ((i & 1) == 0 ? -w : w), y + ((i & 2) == 0 ? -h : h), (i & 4) == 0 ? -d : d));
		for (int[] f : new int[][]{{0, 2, 3, 1}, {4, 6, 7, 5}, {0, 4, 6, 2}, {1, 5, 7, 3}, {2, 6, 7, 3}, {0, 4, 5, 1}}) g.solid(p[f[0]], p[f[1]], p[f[2]], p[f[3]], mix, 1);
	}

	private static void swords(Glow g, double eye) {
		double t = g.t, turn = t * 0.6, r = 0.95;
		for (int i = 0; i < 6; i++) {
			double a = turn + TAU * i / 6, y = eye * 0.66 + Math.sin(t * 1.6 + i * 1.3) * 0.06, shine = glint(t * 1.4 - i * 0.7, 10);
			double x = Math.cos(a) * r, z = Math.sin(a) * r;
			g.shine(x, y - 0.12, z, 0.75, g.c(0, 0.3 + shine * 0.25));
			// The air each blade has just moved through.
			g.sheet(12, s -> v(Math.cos(a - s * 0.5) * r, y + 0.1, Math.sin(a - s * 0.5) * r), s -> v(Math.cos(a - s * 0.5) * r, y - 0.42, Math.sin(a - s * 0.5) * r), s -> g.c(0, 0.3 * (1 - s)), s -> g.c(1, 0.08 * (1 - s)));
			sword(g, a, r, y, Math.sin(t * 1.3 + i) * 0.06, shine);
			g.dot(Shape.SPARK, Math.cos(a) * (r + 0.04), y + 0.1 - frac(t * 0.45 + i / 6.0) * 0.55, Math.sin(a) * (r + 0.04), 0.2 * shine, g.c(0, 1, 0.9));
		}
		// The circle they guard, drawn on the ground.
		double y = 0.04;
		g.sheet(48, ring(0.5, y, 0), ring(1.12, y, 0), s -> g.c(1, 0), s -> g.c(1, 0.2));
		for (double[] c : new double[][]{{1.12, 0.026, 1}, {1.07, 0.01, 1}, {0.86, 0.016, 0}, {0.44, 0.014, 1}})
			g.ribbon(64, true, ring(c[0], y + 0.01, 0), s -> c[1], s -> g.c(c[2], 0.9, 0.7 * glint(s * TAU + turn * 2, 14)));
		for (int i = 0; i < 6; i++) {
			double p = TAU * i / 6 + turn * 0.7, q = p + TAU / 3;
			int c = g.c(1 - i % 2, 0.85, 0.15);
			g.line(on(p, 0.86, y + 0.01), on(q, 0.86, y + 0.01), 0.016, c, c);
		}
		for (int i = 0; i < 12; i++) {
			double a = TAU * i / 12 - turn * 0.5, h = 0.075, lit = glint(a + t * 1.6, 6), c = Math.cos(a), s = Math.sin(a);
			g.plane(RUNES[i % 6], c * 0.965, y + 0.015, s * 0.965, -s * h, 0, c * h, c * h, 0, s * h, g.c(1, 0.65 + lit * 0.35, lit * 0.7));
		}
		for (int i = 0; i < g.sparkles(16); i++) {
			double at = t * 0.4 + hash(i, 1), p = frac(at), a = hash(i, (int) Math.floor(at)) * TAU;
			g.dot(i % 2 == 0 ? Shape.SPARK : Shape.ORB, Math.cos(a) * 0.95, 0.08 + p * 1.2, Math.sin(a) * 0.95, (i % 2 == 0 ? 0.12 : 0.045) * (1 - p), g.c(1 - p, fade(p), 0.4), t);
		}
	}
}
