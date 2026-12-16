package dev.zenith.feature.fx;

import java.util.List;
import java.util.Map;

/**
 * Every particle cosmetic, as where each of its motes is at a given moment. Nothing is stored or random: a mote's
 * place depends only on its number and the time, so the effect looks the same in the world and in the menu preview.
 */
public final class Effects {
	public enum Slot {
		HEAD("Head"), BACK("Back"), AURA("Aura");

		public final String label;

		Slot(String label) {
			this.label = label;
		}
	}

	public enum Sprite {
		ORB, SPARK, STAR, FLAME, HEART, NOTE, NOTES, SNOW, STREAK, SWORD, GEM, RUNE1, RUNE2, RUNE3, CRYSTAL;

		public String file() {
			return "fx_" + name().toLowerCase(java.util.Locale.ROOT);
		}
	}

	/** {@code lift} is how far a head piece pushes the name tag up, in blocks, so both can be seen. */
	public record Style(String id, String name, Slot slot, int count, int color, int color2, double lift) {
	}

	public static final List<Style> ALL = List.of(
			new Style("music", "Music", Slot.HEAD, 112, 0x55E6FF, 0xC77DFF, 0.3),
			new Style("hearts", "Hearts", Slot.HEAD, 50, 0xFF4D6D, 0xFF9EBB, 0.45),
			new Style("halo", "Halo", Slot.HEAD, 114, 0xFFD24A, 0xFFF6D0, 0.4),
			new Style("crown", "Crown", Slot.HEAD, 104, 0xFFB61E, 0xFFF1A8, 0.45),
			new Style("stars", "Constellation", Slot.HEAD, 72, 0xFFF3B0, 0x9AD8FF, 0.4),
			new Style("snow", "Snowfall", Slot.HEAD, 76, 0xEAF6FF, 0x9AD8FF, 0.75),
			new Style("ufo", "Little UFO", Slot.HEAD, 150, 0x9FE8FF, 0x6CFF7A, 0.75),
			new Style("galaxy", "Galaxy", Slot.HEAD, 147, 0x8C7BFF, 0xFF8AD8, 0.65),
			new Style("seal", "Arcane seal", Slot.BACK, 205, 0xB46CFF, 0x4FE3FF, 0),
			new Style("gyro", "Star gyroscope", Slot.BACK, 165, 0xFFD86B, 0x6FB8FF, 0),
			new Style("lotus", "Spirit lotus", Slot.BACK, 244, 0xFF5FB0, 0xFFD0EA, 0),
			new Style("crystals", "Crystal fan", Slot.BACK, 102, 0x7FE9FF, 0xC58CFF, 0),
			new Style("moon", "Crescent moon", Slot.BACK, 196, 0xFFF0A8, 0x9AB8FF, 0),
			new Style("sunwheel", "Sun wheel", Slot.BACK, 169, 0xFFC93C, 0xFF5A1E, 0),
			new Style("orbit", "Orbiters", Slot.AURA, 135, 0x66E0FF, 0xFF66C4, 0),
			new Style("helix", "Double helix", Slot.AURA, 118, 0x7CFF8A, 0x39C8FF, 0),
			new Style("vortex", "Vortex", Slot.AURA, 140, 0xB266FF, 0x4B1FC9, 0),
			new Style("storm", "Lightning storm", Slot.AURA, 106, 0x6FC8FF, 0xC79BFF, 0),
			new Style("pulse", "Beat ring", Slot.AURA, 250, 0x35E0FF, 0xFF4FD8, 0),
			new Style("lovestruck", "Heart ring", Slot.AURA, 76, 0xFF4D6D, 0xFFB3C6, 0),
			new Style("melody", "Rising notes", Slot.AURA, 104, 0xFFD23F, 0xFF66C4, 0),
			new Style("swords", "Spirit swords", Slot.AURA, 152, 0x8FD8FF, 0xFFD86B, 0));

	/** Effects that were replaced, and what took their place. */
	public static final Map<String, String> REPLACED = Map.ofEntries(
			Map.entry("butterflies", "ufo"), Map.entry("dragon", "ufo"), Map.entry("raincloud", "galaxy"), Map.entry("fireflies", "storm"),
			Map.entry("frost", "swords"), Map.entry("angel", "seal"), Map.entry("demon", "lotus"), Map.entry("fairy", "crystals"),
			Map.entry("phoenix", "sunwheel"), Map.entry("cape", "moon"), Map.entry("comet", "gyro"), Map.entry("portal", "lotus"), Map.entry("clockwork", "gyro"));

	public static Style byId(Slot slot, String id) {
		String now = REPLACED.getOrDefault(id, id);
		for (Style s : ALL) if (s.slot == slot && s.id.equals(now)) return s;
		return null;
	}

	/**
	 * One mote: blocks to the wearer's right, up from their feet and ahead of them; size in blocks. A mote with a
	 * direction is turned so its picture's top points that way.
	 */
	public static final class Mote {
		public double right, up, ahead, dirRight, dirUp, dirAhead;
		public float size = 0.1f, alpha = 1f, mix, white;
		public Sprite sprite = Sprite.ORB;

		private void at(double right, double up, double ahead, double size, double alpha, double mix, Sprite sprite) {
			this.right = right;
			this.up = up;
			this.ahead = ahead;
			this.size = (float) size;
			this.alpha = (float) Math.clamp(alpha, 0, 1);
			this.mix = (float) Math.clamp(mix, 0, 1);
			this.sprite = sprite;
			dirRight = dirUp = dirAhead = 0;
			white = 0;
		}

		private void point(double right, double up, double ahead) {
			dirRight = right;
			dirUp = up;
			dirAhead = ahead;
		}

		/** A glowing line from one place to another. */
		private void line(double ar, double au, double aa, double br, double bu, double ba, double alpha, double mix) {
			double dr = br - ar, du = bu - au, da = ba - aa;
			at((ar + br) / 2, (au + bu) / 2, (aa + ba) / 2, Math.sqrt(dr * dr + du * du + da * da), alpha, mix, Sprite.STREAK);
			point(dr, du, da);
		}
	}

	private static final double TAU = Math.PI * 2;

	private Effects() {
	}

	private static double frac(double v) {
		return v - Math.floor(v);
	}

	/** A number from 0 to 1 that is always the same for the same pair. */
	private static double hash(int a, int b) {
		return frac(Math.sin(a * 127.1 + b * 311.7) * 43758.5453);
	}

	private static double fade(double phase) {
		return Math.min(1, Math.min(phase * 5, (1 - phase) * 3));
	}

	private static double lerp(double a, double b, double f) {
		return a + (b - a) * f;
	}

	/** Puts mote {@code i} where it belongs {@code t} seconds in, for someone whose eyes are {@code eye} blocks up. */
	public static void place(Style style, int i, double t, double eye, Mote m) {
		switch (style.slot) {
			case HEAD -> head(style, i, t, eye, m);
			case BACK -> back(style, i, t, eye, m);
			case AURA -> aura(style, i, t, eye, m);
		}
	}

	private static void head(Style style, int i, double t, double eye, Mote m) {
		double top = eye + 0.25;
		switch (style.id) {
			case "music" -> {
				if (i < 96) {
					// Two wavy staff lines circling the head.
					int line = i / 48, k = i % 48;
					double a = TAU * k / 48 + t * 0.7;
					m.at(Math.cos(a) * 0.55, top + 0.06 + line * 0.11 + Math.sin(a * 3 + t * 3) * 0.06, Math.sin(a) * 0.55, 0.045, 0.85, line, Sprite.ORB);
				} else if (i < 104) {
					int k = i - 96;
					double a = TAU * k / 8 + t * 0.7;
					m.at(Math.cos(a) * 0.57, top + 0.15 + Math.sin(a * 3 + t * 3) * 0.06 + Math.sin(t * 4 + k) * 0.03, Math.sin(a) * 0.57,
							0.18 + 0.03 * Math.max(0, Math.sin(t * 8 + k * 2)), 1, k % 2, k % 2 == 0 ? Sprite.NOTE : Sprite.NOTES);
					m.white = 0.15f;
				} else {
					double v = t * 0.9 + hash(i, 2), p = frac(v);
					double a = hash(i, (int) v) * TAU;
					m.at(Math.cos(a) * 0.6, top + p * 0.45, Math.sin(a) * 0.6, 0.1 * Math.sin(p * Math.PI), 1, hash(i, 4), Sprite.SPARK);
				}
			}
			case "hearts" -> {
				if (i >= 48) {
					double a = t * 1.1 + (i - 48) * Math.PI;
					m.at(Math.cos(a) * 0.45, top + 0.12 + Math.sin(t * 2 + i) * 0.05, Math.sin(a) * 0.45,
							0.2 + 0.05 * Math.pow(Math.max(0, Math.sin(t * 6)), 6), 1, 0, Sprite.HEART);
					return;
				}
				int who = i % 12, part = i / 12;
				double v = t * 0.45 + (double) who / 12 - part * 0.035, p = frac(v);
				int cycle = (int) Math.floor(v);
				double a = hash(who, cycle) * TAU + p * 1.5, r = 0.22 + hash(cycle, who) * 0.28;
				m.at(Math.cos(a) * r, eye - 0.05 + p * 0.95, Math.sin(a) * r,
						part == 0 ? 0.09 + 0.08 * Math.min(1, p * 2) : 0.07 - part * 0.012, fade(p) * (1 - part * 0.2), hash(who, 7),
						part == 0 ? Sprite.HEART : Sprite.SPARK);
			}
			case "halo" -> {
				double y = top + 0.3 + Math.sin(t * 2) * 0.025;
				haloMote(i, t, y, m);
				m.up += m.ahead * 0.35;
			}
			case "crown" -> {
				crownMote(i, t, top, m);
			}
			default -> headMore(style, i, t, eye, m);
		}
	}

	private static void haloMote(int i, double t, double y, Mote m) {
				if (i < 80) {
					boolean outer = i < 48;
					int k = outer ? i : i - 48, n = outer ? 48 : 32;
					double a = TAU * k / n + t * (outer ? 0.6 : -1.1), r = outer ? 0.36 : 0.27;
					double glint = Math.pow(Math.max(0, Math.cos(a - t * 3)), 12);
					m.at(Math.cos(a) * r, y + (outer ? 0 : 0.012), Math.sin(a) * r, (outer ? 0.075 : 0.05) + glint * 0.04, 1, outer ? 0.15 : 0.8, Sprite.ORB);
					m.white = (float) glint;
				} else if (i < 96) {
					int k = i - 80;
					double a = TAU * k / 16 + t * 0.6, len = (k % 2 == 0 ? 0.2 : 0.11) * (0.8 + 0.2 * Math.sin(t * 4 + k));
					m.line(Math.cos(a) * 0.4, y, Math.sin(a) * 0.4, Math.cos(a) * (0.4 + len), y + 0.03, Math.sin(a) * (0.4 + len), 0.85, 0.5);
				} else if (i < 100) {
					double a = TAU * (i - 96) / 4 + t * 0.6;
					m.at(Math.cos(a) * 0.36, y + 0.04, Math.sin(a) * 0.36, 0.1, 1, 0, Sprite.GEM);
					m.white = 0.3f;
				} else {
					double v = t * 0.6 + hash(i, 1), p = frac(v);
					double a = hash(i, (int) v) * TAU, r = 0.15 + hash((int) v, i) * 0.3;
					m.at(Math.cos(a) * r, y - p * 0.45, Math.sin(a) * r, 0.085 * Math.sin(p * Math.PI), 1 - p * 0.5, 0.7, Sprite.SPARK);
				}
	}

	private static void crownMote(int i, double t, double top, Mote m) {
				double spin = t * 0.45, y = top + 0.1 + Math.sin(t * 2) * 0.012, r = 0.31;
				if (i < 64) {
					int row = i / 32, k = i % 32;
					double a = TAU * k / 32 + spin;
					m.at(Math.cos(a) * r, y + row * 0.075, Math.sin(a) * r, 0.085, 1, row == 0 ? 0 : 0.35, Sprite.ORB);
					m.white = (float) Math.pow(Math.max(0, Math.cos(a - t * 2.5)), 16);
				} else if (i < 80) {
					// The two sides of each point.
					int k = (i - 64) / 2, edge = i % 2 == 0 ? -1 : 1;
					double a = TAU * k / 8 + spin, foot = a + edge * TAU / 18, peak = k % 2 == 0 ? 0.3 : 0.21;
					m.line(Math.cos(foot) * r, y + 0.07, Math.sin(foot) * r, Math.cos(a) * r, y + peak, Math.sin(a) * r, 1, 0.25);
				} else if (i < 88) {
					int k = i - 80;
					double a = TAU * k / 8 + spin;
					m.at(Math.cos(a) * r, y + (k % 2 == 0 ? 0.33 : 0.24), Math.sin(a) * r, k % 2 == 0 ? 0.11 : 0.085, 1, 1, Sprite.STAR);
				} else if (i < 96) {
					int k = i - 88;
					double a = TAU * (k + 0.5) / 8 + spin;
					m.at(Math.cos(a) * (r + 0.02), y + 0.038, Math.sin(a) * (r + 0.02), 0.085, 1, 0, Sprite.GEM);
					m.white = 0.55f;
				} else {
					double v = t * 0.8 + hash(i, 1), p = frac(v);
					double a = hash(i, (int) v) * TAU;
					m.at(Math.cos(a) * 0.36, y + hash((int) v, i) * 0.32, Math.sin(a) * 0.36, 0.14 * Math.sin(p * Math.PI), 1, 1, Sprite.SPARK);
				}
	}

	private static void headMore(Style style, int i, double t, double eye, Mote m) {
		double top = eye + 0.25;
		switch (style.id) {
			case "stars" -> {
				// Stars on a slowly turning dome, joined by fine lines of light.
				if (i < 62) {
					boolean star = i < 14;
					int a1 = star ? i : (i - 14) / 4, b1 = (a1 + 1) % 14;
					double part = star ? 0 : ((i - 14) % 4 + 1) / 5.0;
					double[] p = starAt(a1, t, top), q = starAt(b1, t, top);
					double tw = 0.5 + 0.5 * Math.sin(t * 3 + a1 * 2.1);
					if (star) m.at(p[0], p[1], p[2], 0.11 + 0.09 * tw, 1, hash(i, 5), Sprite.STAR);
					else m.at(lerp(p[0], q[0], part), lerp(p[1], q[1], part), lerp(p[2], q[2], part), 0.032,
							0.35 + 0.5 * Math.max(0, Math.sin(t * 2.5 - part * 4 - a1)), 1, Sprite.ORB);
				} else {
					double v = t * 0.8 + hash(i, 3), p = frac(v);
					double a = hash(i, (int) v) * TAU, r = 0.3 + hash((int) v, i) * 0.45;
					m.at(Math.cos(a) * r, eye - 0.1 + hash(i + 11, (int) v) * 0.75, Math.sin(a) * r, 0.12 * Math.sin(p * Math.PI), 1, hash(i, 5), Sprite.SPARK);
				}
			}
			case "snow" -> {
				if (i < 44) {
					double v = t * 0.33 + hash(i, 1), p = frac(v);
					int c = (int) Math.floor(v);
					double a = hash(i, c) * TAU, r = Math.sqrt(hash(c, i)) * 0.72;
					m.at(Math.cos(a) * r + Math.sin(t * 2 + i) * 0.05, top + 0.68 - p * 1.45, Math.sin(a) * r,
							i % 7 == 0 ? 0.17 : 0.06 + hash(i, 2) * 0.06, fade(p), hash(i, 9) * 0.6, Sprite.SNOW);
				} else if (i < 56) {
					double v = t * 0.9 + hash(i, 6), p = frac(v);
					double a = hash(i, (int) v) * TAU;
					m.at(Math.cos(a) * 0.5, top + hash((int) v, i) * 0.6 - 0.2, Math.sin(a) * 0.5, 0.1 * Math.sin(p * Math.PI), 1, 0, Sprite.SPARK);
				} else {
					int k = i - 56;
					double a = TAU * k / 20 + t * 0.25, r = 0.42 + 0.1 * hash(k, 1);
					m.at(Math.cos(a) * r, top + 0.66 + Math.sin(t + k) * 0.03, Math.sin(a) * r, 0.3, 0.33, 0.7, Sprite.ORB);
				}
			}
			case "ufo" -> {
				// A saucer that drifts about over your head, shining a beam down onto it.
				double x = Math.sin(t * 0.9) * 0.1, z = Math.cos(t * 0.7) * 0.08, y = top + 0.5 + Math.sin(t * 2.2) * 0.035;
				double tilt = Math.sin(t * 0.9 + 1.2) * 0.12;
				if (i < 104) {
					// The hull, as rings stacked from the belly to the dome.
					double r, h, mix = 0, size = 0.055, a;
					if (i < 48) {
						a = TAU * i / 48;
						r = 0.4;
						h = 0;
						size = 0.07;
					} else if (i < 72) {
						a = TAU * (i - 48) / 24;
						r = 0.27;
						h = 0.065;
					} else if (i < 90) {
						a = TAU * (i - 72) / 18;
						r = 0.16;
						h = 0.13;
						mix = 1;
					} else if (i < 98) {
						a = TAU * (i - 90) / 8;
						r = 0.09;
						h = 0.18;
						mix = 1;
					} else {
						a = TAU * (i - 98) / 6;
						r = 0.21;
						h = -0.06;
					}
					m.at(x + Math.cos(a) * r, y + h + Math.cos(a) * r * tilt, z + Math.sin(a) * r, size, 1, mix, Sprite.ORB);
					m.white = i < 48 ? 0.15f : 0;
				} else if (i < 112) {
					// Lights chasing round the rim.
					double a = TAU * (i - 104) / 8 + t * 2.4;
					boolean lit = ((int) Math.floor(t * 6) + i) % 2 == 0;
					m.at(x + Math.cos(a) * 0.41, y - 0.01 + Math.cos(a) * 0.41 * tilt, z + Math.sin(a) * 0.41, lit ? 0.15 : 0.09, 1, lit ? 1 : 0, Sprite.ORB);
					m.white = lit ? 0.5f : 0;
				} else if (i < 144) {
					// The beam: rings of light travelling down to your head.
					int ring = (i - 112) / 8, k = (i - 112) % 8;
					double p = frac(t * 0.9 + ring / 4.0), a = TAU * k / 8 + t + ring, r = 0.09 + p * 0.22;
					m.at(x * (1 - p) + Math.cos(a) * r, y - 0.08 - p * 0.42, z * (1 - p) + Math.sin(a) * r, 0.055, fade(p) * 0.9, 1, Sprite.ORB);
				} else {
					double v = t * 0.7 + hash(i, 1), p = frac(v);
					double a = hash(i, (int) v) * TAU, r = 0.5 + hash((int) v, i) * 0.3;
					m.at(Math.cos(a) * r, top + 0.2 + hash(i, 6) * 0.6, Math.sin(a) * r, 0.1 * Math.sin(p * Math.PI), 1, 0.3, Sprite.STAR);
					m.white = 0.6f;
				}
			}
			case "galaxy" -> {
				double cy = top + 0.5 + Math.sin(t * 1.4) * 0.02;
				double x = 0, y = 0, z = 0;
				if (i < 3) {
					m.at(0, cy, 0, i == 0 ? 0.42 : i == 1 ? 0.24 : 0.16, i == 0 ? 0.45 : 1, i == 0 ? 0.6 : 0, i == 2 ? Sprite.STAR : Sprite.ORB);
					m.white = i == 0 ? 0.3f : 0.85f;
					return;
				} else if (i < 111) {
					int arm = (i - 3) % 3, k = (i - 3) / 3;
					double p = (k + 1) / 36.0, a = arm * TAU / 3 + p * 4.3 + t * 0.9, r = 0.07 + p * 0.55;
					x = Math.cos(a) * r + (hash(i, 1) - 0.5) * 0.07;
					z = Math.sin(a) * r + (hash(i, 2) - 0.5) * 0.07;
					y = (hash(i, 3) - 0.5) * 0.04;
					m.at(0, 0, 0, i % 9 == 0 ? 0.085 : 0.075 - p * 0.04, 1 - p * 0.35, p, i % 9 == 0 ? Sprite.SPARK : Sprite.ORB);
					m.white = (float) Math.max(0, 0.6 - p * 1.5);
				} else if (i < 133) {
					// Two planets, each with a ring.
					int k = i - 111, which = k < 11 ? 0 : 1, part = k % 11;
					double a = -t * (which == 0 ? 0.8 : 0.55) + which * Math.PI, r = which == 0 ? 0.68 : 0.8;
					x = Math.cos(a) * r;
					z = Math.sin(a) * r;
					y = which == 0 ? 0.04 : -0.06;
					if (part > 0) {
						double b = TAU * part / 10 + t * 2, ring = which == 0 ? 0.1 : 0.07;
						x += Math.cos(b) * ring;
						z += Math.sin(b) * ring;
						y += Math.sin(b) * 0.025;
					}
					m.at(0, 0, 0, part == 0 ? 0.13 - which * 0.035 : 0.03, 1, which, Sprite.ORB);
				} else {
					double v = t * 0.6 + hash(i, 4), p = frac(v);
					double a = hash(i, (int) v) * TAU, r = 0.2 + hash((int) v, i) * 0.6;
					x = Math.cos(a) * r;
					z = Math.sin(a) * r;
					y = (hash(i, 8) - 0.5) * 0.4;
					m.at(0, 0, 0, 0.1 * Math.sin(p * Math.PI), 1, 0.5, Sprite.STAR);
					m.white = 0.6f;
				}
				// The whole disk leans a little.
				m.right = x;
				m.up = cy + y + z * 0.22;
				m.ahead = z;
			}
			default -> m.at(0, eye, 0, 0, 0, 0, Sprite.ORB);
		}
	}

	private static double[] starAt(int s, double t, double top) {
		double a = TAU * s / 14 + t * 0.35 + hash(s, 2) * 0.3, r = 0.4 + hash(s, 3) * 0.22;
		return new double[]{Math.cos(a) * r, top - 0.05 + (s % 2) * 0.28 + hash(s, 4) * 0.18, Math.sin(a) * r};
	}

	/** A mote on the flat picture behind your back: across, up from its middle, and how far back. */
	private static void behind(Mote m, double x, double y, double depth, double middle, double size, double alpha, double mix, Sprite sprite) {
		m.at(x, middle + y, -depth, size, alpha, mix, sprite);
	}

	/** A glowing line on that same picture. */
	private static void stroke(Mote m, double ax, double ay, double bx, double by, double depth, double middle, double alpha, double mix) {
		m.line(ax, middle + ay, -depth, bx, middle + by, -depth, alpha, mix);
	}

	private static void back(Style style, int i, double t, double eye, Mote m) {
		double mid = eye - 0.35;
		switch (style.id) {
			case "seal" -> {
				// A turning magic circle: two rings with runes between them, a six-pointed star and an eye in the middle.
				double breathe = 1 + Math.sin(t * 1.8) * 0.025;
				if (i < 112) {
					boolean outer = i < 64;
					int k = outer ? i : i - 64, n = outer ? 64 : 48;
					double a = TAU * k / n + t * (outer ? 0.25 : -0.35), r = (outer ? 1.08 : 0.84) * breathe;
					double glint = Math.pow(Math.max(0, Math.cos(a - t * 2.2)), 14);
					behind(m, Math.cos(a) * r, Math.sin(a) * r, 0.36, mid, (outer ? 0.06 : 0.048) + glint * 0.04, 1, outer ? 0 : 1, Sprite.ORB);
					m.white = (float) glint;
				} else if (i < 122) {
					int k = i - 112;
					double a = TAU * k / 10 + t * 0.25;
					behind(m, Math.cos(a) * 0.96 * breathe, Math.sin(a) * 0.96 * breathe, 0.36, mid, 0.17, 1, 0.5,
							k % 3 == 0 ? Sprite.RUNE1 : k % 3 == 1 ? Sprite.RUNE2 : Sprite.RUNE3);
					m.white = (float) (0.7 * Math.max(0, Math.sin(t * 3 - k * 0.63)));
				} else if (i < 146) {
					// Two triangles, each edge in four short strokes.
					int edge = (i - 122) / 4, part = (i - 122) % 4;
					double a = TAU * edge / 6 - t * 0.35 + Math.PI / 2, b = a + TAU / 3;
					double f = part / 4.0, g = (part + 1) / 4.0, r = 0.82 * breathe;
					stroke(m, lerp(Math.cos(a), Math.cos(b), f) * r, lerp(Math.sin(a), Math.sin(b), f) * r,
							lerp(Math.cos(a), Math.cos(b), g) * r, lerp(Math.sin(a), Math.sin(b), g) * r, 0.37, mid, 0.95, edge % 2);
				} else if (i < 178) {
					double a = TAU * (i - 146) / 32 + t * 0.6;
					behind(m, Math.cos(a) * 0.4, Math.sin(a) * 0.4, 0.36, mid, 0.05, 0.9, 0.3, Sprite.ORB);
				} else if (i < 184) {
					double a = TAU * (i - 178) / 6 - t * 0.35 + Math.PI / 2;
					behind(m, Math.cos(a) * 0.82 * breathe, Math.sin(a) * 0.82 * breathe, 0.34, mid, 0.15, 1, 1, Sprite.GEM);
					m.white = 0.4f;
				} else if (i == 184) {
					behind(m, 0, 0, 0.36, mid, 0.26 + 0.05 * Math.sin(t * 3), 1, 0, Sprite.STAR);
					m.white = 0.7f;
				} else {
					double v = t * 0.5 + hash(i, 1), p = frac(v);
					double a = hash(i, (int) v) * TAU, r = 0.3 + hash((int) v, i) * 0.8;
					behind(m, Math.cos(a) * r, Math.sin(a) * r + p * 0.35, 0.33, mid, 0.11 * Math.sin(p * Math.PI), 1, 0.5, Sprite.SPARK);
				}
			}
			case "gyro" -> {
				// Three rings of light tumbling inside one another round a bright star.
				if (i < 132) {
					int ring = i < 56 ? 0 : i < 100 ? 1 : 2;
					int k = i - (ring == 0 ? 0 : ring == 1 ? 56 : 100), n = ring == 0 ? 56 : ring == 1 ? 44 : 32;
					double a = TAU * k / n + t * (0.5 + ring * 0.25);
					double[] p = gyroAt(ring, a, t);
					double glint = Math.pow(Math.max(0, Math.cos(a - t * (3 + ring))), 10);
					behind(m, p[0], p[1], 0.62 - p[2] * 0.35, mid, 0.075 - ring * 0.008 + glint * 0.05, 1, ring == 1 ? 1 : 0, Sprite.ORB);
					m.white = (float) glint;
				} else if (i < 135) {
					int ring = i - 132;
					double[] p = gyroAt(ring, t * (2.2 + ring * 0.5) + ring * 2, t);
					behind(m, p[0], p[1], 0.6 - p[2] * 0.35, mid, 0.3, 1, ring == 1 ? 1 : 0, Sprite.STAR);
					m.white = 0.55f;
				} else if (i == 135) {
					behind(m, 0, 0, 0.68, mid, 0.62 + 0.06 * Math.sin(t * 3), 0.45, 0, Sprite.ORB);
				} else if (i == 136) {
					behind(m, 0, 0, 0.62, mid, 0.34 + 0.05 * Math.sin(t * 3), 1, 0, Sprite.STAR);
					m.white = 0.7f;
				} else {
					double v = t * 0.55 + hash(i, 1), p = frac(v);
					int cycle = (int) Math.floor(v);
					double a = hash(i, cycle) * TAU, r = 0.5 + hash(cycle, i) * 0.7;
					behind(m, Math.cos(a) * r, Math.sin(a) * r, 0.5, mid, 0.13 * Math.sin(p * Math.PI), 1, hash(i, 3), Sprite.SPARK);
					m.white = 0.4f;
				}
			}
			case "lotus" -> {
				// A lotus of light opening behind you: seven tall petals, four shorter ones in front, ripples below.
				double open = 0.93 + Math.sin(t * 1.3) * 0.07;
				if (i < 176) {
					boolean outline = i < 132;
					int petal = outline ? i / 12 : (i - 132) / 4;
					boolean back = petal < 7;
					double lean = (back ? (petal - 3) * 0.5 : (petal - 8.5) * 0.56) * open;
					double length = back ? 1.28 - Math.abs(petal - 3) * 0.08 : 0.82, wide = back ? 0.19 : 0.17;
					double depth = back ? 0.45 : 0.38;
					if (outline) {
						int side = i % 12 < 6 ? -1 : 1, part = i % 6;
						double[] a = petalAt(lean, length, wide * side, part / 6.0), b = petalAt(lean, length, wide * side, (part + 1) / 6.0);
						stroke(m, a[0], a[1], b[0], b[1], depth, mid, 1, back ? part / 8.0 : 0.35 + part / 9.0);
						m.size = (float) Math.max(m.size * 1.2, 0.17);
						m.white = (float) Math.pow(Math.max(0, Math.sin(t * 2.6 - part * 0.7 - petal * 0.4)), 8) * 0.7f;
					} else {
						// The vein up the middle of each petal.
						int k = (i - 132) % 4;
						double[] p = petalAt(lean, length, 0, (k + 1) / 6.0);
						behind(m, p[0], p[1], depth, mid, 0.07 - k * 0.008, 0.85, 1, Sprite.ORB);
					}
				} else if (i < 216) {
					int ring = (i - 176) / 20, k = (i - 176) % 20;
					double a = TAU * k / 20 + t * (ring == 0 ? 0.4 : -0.3), grow = frac(t * 0.35 + ring * 0.5);
					double r = 0.45 + grow * 0.6;
					behind(m, Math.cos(a) * r, -0.55 + Math.sin(a) * r * 0.22, 0.4, mid, 0.06, fade(grow), 0.8, Sprite.ORB);
				} else if (i == 216) {
					behind(m, 0, -0.38, 0.36, mid, 0.34 + 0.05 * Math.sin(t * 3), 1, 1, Sprite.STAR);
					m.white = 0.6f;
				} else if (i < 226) {
					int k = i - 217;
					double a = (k - 4) * 0.27, r = 0.34 + (k % 2) * 0.09 + Math.sin(t * 2 + k) * 0.02;
					behind(m, Math.sin(a) * r, -0.45 + Math.cos(a) * r, 0.35, mid, 0.09, 1, 0, Sprite.GEM);
					m.white = 0.75f;
				} else {
					double v = t * 0.4 + hash(i, 1), p = frac(v);
					int cycle = (int) Math.floor(v);
					behind(m, (hash(i, cycle) - 0.5) * 2 + Math.sin(t * 2 + i) * 0.06, -0.4 + p * 1.6, 0.4, mid,
							0.11 * Math.sin(p * Math.PI), 1, hash(i, 3), Sprite.SPARK);
				}
			}
			case "crystals" -> {
				// Seven shards of crystal fanned out behind you, each bobbing on its own.
				if (i < 14) {
					int k = i % 7, from = Math.abs(k - 3);
					double[] p = shardAt(k, t);
					double size = 0.72 - from * 0.08;
					if (i < 7) {
						behind(m, p[0], p[1], 0.4, mid, size, 1, k % 2 == 0 ? 0 : 1, Sprite.CRYSTAL);
						m.point(Math.sin(p[2]), Math.cos(p[2]), 0);
					} else {
						behind(m, p[0], p[1], 0.44, mid, size * 0.75, 0.28 + 0.14 * Math.sin(t * 2.4 + k), k % 2 == 0 ? 0 : 1, Sprite.ORB);
					}
				} else if (i < 28) {
					int k = (i - 14) % 7, which = (i - 14) / 7;
					double[] p = shardAt(k, t);
					double a = t * (1.6 + which * 0.5) + k * 1.3 + which * Math.PI;
					behind(m, p[0] + Math.cos(a) * 0.2, p[1] + Math.sin(a) * 0.1, 0.4 + Math.sin(a) * 0.08, mid, 0.11, 1, which, Sprite.CRYSTAL);
					m.point(Math.cos(a) * 0.3, 1, 0);
					m.white = 0.3f;
				} else if (i < 76) {
					// A thread of light joining them.
					double f = (i - 28) / 47.0, a = lerp(-1.85, 1.85, f);
					behind(m, Math.sin(a) * 0.55, Math.cos(a) * 0.55 - 0.1, 0.38, mid, 0.04,
							0.35 + 0.65 * Math.max(0, Math.sin(t * 3 - f * 9)), f, Sprite.ORB);
				} else {
					double v = t * 0.7 + hash(i, 1), p = frac(v);
					int cycle = (int) Math.floor(v);
					behind(m, (hash(i, cycle) - 0.5) * 2.4, hash(cycle, i) * 1.5 - 0.5 - p * 0.25, 0.36, mid, 0.13 * Math.sin(p * Math.PI), 1, hash(i, 3), Sprite.SPARK);
					m.white = 0.4f;
				}
			}
			case "moon" -> {
				// A big crescent with stars hanging off its tip.
				double sway = Math.sin(t * 1.3) * 0.05, lean = 0.55 + sway;
				if (i < 160) {
					// Five curves from the outer edge of the crescent to the inner one.
					int curve = i / 32, k = i % 32;
					double a = Math.PI * k / 31.0, wide = 1 - curve * 0.135;
					double x = -Math.sin(a) * 0.92 * wide, y = Math.cos(a) * 0.92;
					boolean edge = curve == 0 || curve == 4;
					behind(m, x * Math.cos(lean) - y * Math.sin(lean) + 0.12, x * Math.sin(lean) + y * Math.cos(lean), 0.42, mid,
							edge ? 0.07 : 0.11, edge ? 1 : 0.5, edge ? 0 : curve / 5.0, Sprite.ORB);
					m.white = (float) Math.pow(Math.max(0, Math.cos(a * 2 - t * 2.2)), 10) * 0.8f;
				} else if (i < 178) {
					// Three threads with a star on the end of each.
					int thread = (i - 160) / 6, k = (i - 160) % 6;
					double tipX = -0.92 * Math.cos(lean) * 0 - 0.92 * Math.sin(lean) + 0.12, tipY = 0.92 * Math.cos(lean);
					double hang = 0.35 + thread * 0.27, x = tipX + thread * 0.3, y = tipY - thread * 0.08;
					double swing = Math.sin(t * 2 + thread * 1.7) * 0.09, f = (k + 1) / 6.0;
					if (k < 5) behind(m, x + swing * f, y - hang * f, 0.36, mid, 0.032, 0.75, 1, Sprite.ORB);
					else {
						behind(m, x + swing * f, y - hang * f, 0.35, mid, 0.2 + 0.05 * Math.sin(t * 4 + thread), 1, 0, Sprite.STAR);
						m.white = 0.3f;
					}
				} else {
					double v = t * 0.45 + hash(i, 1), p = frac(v);
					int cycle = (int) Math.floor(v);
					behind(m, (hash(i, cycle) - 0.5) * 2.3, (hash(cycle, i) - 0.5) * 2.1, 0.45, mid, 0.15 * Math.sin(p * Math.PI), 1, hash(i, 3), Sprite.STAR);
					m.white = 0.5f;
				}
			}
			case "sunwheel" -> {
				// A blazing wheel: rays that stretch and shrink around a ring of fire.
				double turn = t * 0.45;
				if (i < 48) {
					double a = TAU * i / 48 - turn;
					behind(m, Math.cos(a) * 0.55, Math.sin(a) * 0.55, 0.4, mid, 0.075, 1, 0, Sprite.ORB);
					m.white = (float) (0.3 + 0.3 * Math.sin(a * 6 + t * 5));
				} else if (i < 96) {
					// Sixteen rays, long and short in turn, three strokes each so they taper.
					int ray = (i - 48) / 3, part = (i - 48) % 3;
					double a = TAU * ray / 16 + turn;
					double len = (ray % 2 == 0 ? 0.56 : 0.32) * (0.85 + 0.15 * Math.sin(t * 3.4 + ray * 1.9));
					double r0 = 0.62 + len * part / 3, r1 = 0.62 + len * (part + 1) / 3;
					stroke(m, Math.cos(a) * r0, Math.sin(a) * r0, Math.cos(a) * r1, Math.sin(a) * r1, 0.41, mid, 1 - part * 0.25, part / 2.0);
					m.size *= (float) (1.7 - part * 0.4);
				} else if (i < 104) {
					double a = TAU * (i - 96) / 8 + turn;
					behind(m, Math.cos(a) * 1.25, Math.sin(a) * 1.25, 0.4, mid, 0.13, 1, 0.5, Sprite.GEM);
					m.point(Math.cos(a), Math.sin(a), 0);
				} else if (i < 144) {
					double a = TAU * (i - 104) / 40 + turn * 0.6;
					behind(m, Math.cos(a) * 0.4, Math.sin(a) * 0.4, 0.39, mid, 0.04, 0.8, 0.5, Sprite.ORB);
				} else if (i == 144) {
					behind(m, 0, 0, 0.45, mid, 0.85 + 0.06 * Math.sin(t * 2.6), 0.35, 0.3, Sprite.ORB);
				} else {
					double v = t * 0.8 + hash(i, 1), p = frac(v);
					double a = hash(i, (int) v) * TAU, r = 0.55 + p * 0.85;
					behind(m, Math.cos(a) * r, Math.sin(a) * r + p * p * 0.3, 0.37, mid, 0.13 * (1 - p), 1, p, Sprite.FLAME);
					m.point(Math.cos(a), Math.sin(a) + p, 0);
				}
			}
			default -> m.at(0, eye, 0, 0, 0, 0, Sprite.ORB);
		}
	}

	/** A point partway up one side of a lotus petal leaning this far from upright, as {across, up}. */
	private static double[] petalAt(double lean, double length, double wide, double s) {
		double along = 0.08 + length * s, off = wide * Math.sin(Math.PI * Math.pow(s, 0.75)) * (1 - s * 0.15);
		return new double[]{Math.sin(lean) * along + Math.cos(lean) * off, -0.5 + Math.cos(lean) * along - Math.sin(lean) * off};
	}

	/** A point on one ring of the gyroscope, as {across, up, towards you}. Each ring tumbles its own way. */
	private static double[] gyroAt(int ring, double a, double t) {
		double r = 1.08 - ring * 0.24;
		double tip = t * (0.7 + ring * 0.35) + ring * 1.1, swing = t * (0.45 - ring * 0.4) + ring * 2.1;
		double x = Math.cos(a) * r, y = Math.sin(a) * r;
		double up = y * Math.cos(tip), near = y * Math.sin(tip);
		return new double[]{x * Math.cos(swing) - near * Math.sin(swing), up, x * Math.sin(swing) + near * Math.cos(swing)};
	}

	/** A crystal in the fan, as {across, up, which way it leans}. */
	private static double[] shardAt(int k, double t) {
		double a = (k - 3) * 0.6, r = 0.9 + Math.sin(t * 1.9 + k * 1.4) * 0.055;
		return new double[]{Math.sin(a) * r, Math.cos(a) * r - 0.1, a + Math.sin(t * 1.3 + k) * 0.06};
	}

	private static void aura(Style style, int i, double t, double eye, Mote m) {
		switch (style.id) {
			case "orbit" -> {
				// Three glowing worlds on tilted, slowly turning rings, each pulling a long smooth trail.
				if (i < 123) {
					int who = i / 41, k = i % 41;
					double tilt = 0.5, lean = who * TAU / 3 + t * 0.25;
					double a = t * 2.4 + who * TAU / 3 - Math.max(0, k - 8) * 0.062;
					double[] p = ringAt(a, lean, tilt, 0.82, eye * 0.62);
					if (k == 0) {
						m.at(p[0], p[1], p[2], 0.27, 1, who / 2.0, Sprite.ORB);
						m.white = 0.25f;
					} else if (k == 1) {
						m.at(p[0], p[1], p[2], 0.3 + 0.05 * Math.sin(t * 7 + who), 0.9, who / 2.0, Sprite.STAR);
						m.white = 0.75f;
					} else if (k < 9) {
						double b = TAU * (k - 2) / 7 + t * 5;
						m.at(p[0] + Math.cos(b) * 0.16, p[1] + Math.sin(b) * 0.06, p[2] + Math.sin(b) * 0.16, 0.045, 1, who / 2.0, Sprite.ORB);
					} else {
						double[] q = ringAt(a - 0.12, lean, tilt, 0.82, eye * 0.62);
						double fadeOut = Math.pow(1 - (k - 9) / 32.0, 0.6);
						m.line(q[0], q[1], q[2], p[0], p[1], p[2], fadeOut, who / 2.0);
						m.size *= (float) (1.4 + fadeOut);
					}
				} else {
					double v = t * 0.7 + hash(i, 1), p = frac(v);
					double a = hash(i, (int) v) * TAU;
					m.at(Math.cos(a) * 0.85, eye * (0.2 + hash((int) v, i) * 0.9), Math.sin(a) * 0.85, 0.13 * Math.sin(p * Math.PI), 1, hash(i, 2), Sprite.SPARK);
				}
			}
			case "helix" -> {
				if (i < 72) {
					int strand = i % 2, k = i / 2;
					double p = frac(k / 36.0 + t * 0.2);
					double a = p * TAU * 2 + t * 1.2 + strand * Math.PI;
					m.at(Math.cos(a) * 0.6, p * (eye + 0.45), Math.sin(a) * 0.6, k % 6 == 0 ? 0.16 : 0.1, fade(p), strand, Sprite.ORB);
					m.white = k % 6 == 0 ? 0.6f : 0;
				} else if (i < 108) {
					// The rungs between the two strands.
					int rung = (i - 72) / 3, part = (i - 72) % 3;
					double p = frac(rung / 12.0 + t * 0.2);
					double a = p * TAU * 2 + t * 1.2, r = 0.3 * (part - 1);
					m.at(Math.cos(a) * r, p * (eye + 0.45), Math.sin(a) * r, 0.055, fade(p) * 0.85, part / 2.0, Sprite.ORB);
				} else {
					double v = t * 0.8 + hash(i, 1), p = frac(v);
					double a = hash(i, (int) v) * TAU;
					m.at(Math.cos(a) * 0.72, hash((int) v, i) * (eye + 0.4), Math.sin(a) * 0.72, 0.12 * Math.sin(p * Math.PI), 1, 0.5, Sprite.SPARK);
				}
			}
			case "vortex" -> {
				if (i < 104) {
					int arm = i % 4, k = i / 4;
					double p = frac(k / 26.0 + t * 0.3), q = Math.max(0, p - 0.035);
					double a = p * 8 + t * 2.4 + arm * TAU / 4, b = q * 8 + t * 2.4 + arm * TAU / 4;
					double ra = 0.3 + p * 0.68, rb = 0.3 + q * 0.68;
					m.line(Math.cos(b) * rb, q * (eye + 0.4), Math.sin(b) * rb, Math.cos(a) * ra, p * (eye + 0.4), Math.sin(a) * ra, fade(p), p);
					m.size *= 1.5f;
				} else if (i < 120) {
					int k = i - 104;
					double p = frac(hash(k, 1) + t * 0.22);
					double a = hash(k, 2) * TAU + t * 3.4, r = 0.42 + p * 0.7;
					m.at(Math.cos(a) * r, p * (eye + 0.5), Math.sin(a) * r, 0.05 + hash(k, 3) * 0.08, fade(p), hash(k, 4), Sprite.GEM);
					m.point(Math.sin(t * 4 + k), Math.cos(t * 4 + k), 0);
				} else {
					double a = TAU * (i - 120) / 20 - t * 1.6;
					m.at(Math.cos(a) * 0.45, 0.06, Math.sin(a) * 0.45, 0.14, 0.75, 1, Sprite.ORB);
				}
			}
			case "storm" -> {
				if (i < 60) {
					// Five bolts, each striking a new jagged path several times a second.
					int bolt = i / 12, part = i % 12;
					int strike = (int) Math.floor(t * 8 + bolt * 0.37);
					double age = frac(t * 8 + bolt * 0.37);
					boolean branch = part >= 9;
					int from = branch ? 3 + (part - 9) * 2 : part;
					double[] a = boltAt(bolt, strike, from, eye), b = boltAt(bolt, strike, branch ? from : from + 1, eye);
					if (branch) {
						b[0] += (hash(strike, i) - 0.5) * 0.45;
						b[1] += (hash(i, strike) - 0.3) * 0.3;
						b[2] += (hash(strike + 5, i) - 0.5) * 0.45;
					}
					double on = hash(bolt, strike) < 0.6 ? 1 - age * 0.55 : 0;
					m.line(a[0], a[1], a[2], b[0], b[1], b[2], on, branch ? 1 : hash(bolt, 3));
					m.size *= branch ? 0.9f : 1.25f;
					m.white = branch ? 0.2f : 0.55f;
				} else if (i < 66) {
					int k = i - 60;
					double a = t * 3.2 + TAU * k / 6;
					m.at(Math.cos(a) * 0.82, eye * 0.6 + Math.sin(t * 4 + k * 2) * 0.35, Math.sin(a) * 0.82, 0.17, 1, k % 2, Sprite.ORB);
					m.white = 0.35f;
				} else if (i < 90) {
					int k = i - 66;
					double a = TAU * k / 24 + t * 0.8, b = a + TAU / 24;
					double r = 0.8 + (hash(k, (int) (t * 12)) - 0.5) * 0.12, r2 = 0.8 + (hash((k + 1) % 24, (int) (t * 12)) - 0.5) * 0.12;
					m.line(Math.cos(a) * r, 0.07, Math.sin(a) * r, Math.cos(b) * r2, 0.07, Math.sin(b) * r2, 0.9, 0.4);
				} else {
					double v = t * 1.6 + hash(i, 1), p = frac(v);
					int c = (int) Math.floor(v);
					double a = hash(i, c) * TAU, r = 0.7 + hash(c, i) * 0.3;
					m.at(Math.cos(a) * r, 0.1 + p * hash(i + 2, c) * eye, Math.sin(a) * r, 0.14 * (1 - p), 1, hash(i, 3), Sprite.SPARK);
				}
			}
			case "pulse" -> {
				// A spectrum of bars around the feet that jumps on a steady beat, with a ring thrown out each time.
				double beat = frac(t * 2), kick = Math.pow(1 - beat, 3);
				if (i < 160) {
					int bar = i / 5, step = i % 5;
					double a = TAU * bar / 32 + t * 0.25;
					int mirrored = bar < 16 ? bar : 31 - bar;
					double wave = Math.abs(Math.sin(mirrored * 0.75 + t * 3.1) * Math.sin(mirrored * 0.31 - t * 4.7));
					double height = 0.06 + wave * 0.42 + kick * 0.2 * (0.4 + hash(mirrored, (int) (t * 2)));
					double y = step * 0.095;
					m.at(Math.cos(a) * 0.95, 0.08 + y, Math.sin(a) * 0.95, 0.12, y <= height ? 1 : 0, step / 4.0, Sprite.ORB);
					m.white = y <= height && y + 0.095 > height ? 0.5f : 0;
				} else if (i < 240) {
					int ring = (i - 160) / 40, k = (i - 160) % 40;
					double p = frac(t + ring * 0.5), a = TAU * k / 40 - t * 0.25;
					double r = 1.0 + p * 0.85;
					m.at(Math.cos(a) * r, 0.07, Math.sin(a) * r, 0.1 * (1 - p) + 0.03, (1 - p) * 0.9, p, Sprite.ORB);
				} else {
					int k = i - 240;
					double v = t * 0.8 + hash(k, 1), p = frac(v);
					double a = hash(k, (int) v) * TAU;
					m.at(Math.cos(a) * 1.05, 0.3 + p * (eye * 0.9), Math.sin(a) * 1.05, 0.15 + 0.04 * kick, fade(p), hash(k, 2), k % 2 == 0 ? Sprite.NOTE : Sprite.NOTES);
					m.white = (float) (0.3 * kick);
				}
			}
			case "lovestruck" -> {
				double y = eye * 0.62;
				if (i < 12) {
					double a = -t * 1.2 + i * TAU / 12;
					m.at(Math.cos(a) * 0.8, y + Math.sin(t * 2.4 + i * 1.4) * 0.18, Math.sin(a) * 0.8,
							(i % 2 == 0 ? 0.2 : 0.14) + 0.05 * Math.pow(Math.max(0, Math.sin(t * 5 + i)), 4), 1, i % 2, Sprite.HEART);
				} else if (i < 60) {
					double pos = (i - 12) / 4.0, a = -t * 1.2 + pos * TAU / 12;
					m.at(Math.cos(a) * 0.8, y + Math.sin(t * 2.4 + pos * 1.4) * 0.18, Math.sin(a) * 0.8, 0.04, (i - 12) % 4 == 0 ? 0 : 0.85, 0.6, Sprite.ORB);
				} else {
					double v = t * 0.6 + hash(i, 1), p = frac(v);
					double a = hash(i, (int) v) * TAU, r = 0.55 + hash((int) v, i) * 0.4;
					m.at(Math.cos(a) * r, y - 0.5 + p * 1.1, Math.sin(a) * r, 0.08 * Math.sin(p * Math.PI) + 0.02, fade(p), hash(i, 2), i % 2 == 0 ? Sprite.HEART : Sprite.SPARK);
				}
			}
			case "melody" -> {
				if (i < 80) {
					// Two ribbons of music paper winding upward.
					int line = i / 40, k = i % 40;
					double p = frac(k / 40.0 + t * 0.12);
					double a = p * TAU * 1.5 + t * 0.4 + line * Math.PI;
					m.at(Math.cos(a) * 0.72, 0.1 + p * (eye + 0.35), Math.sin(a) * 0.72, 0.05, fade(p), line, Sprite.ORB);
				} else if (i < 94) {
					int k = i - 80, line = k % 2;
					double p = frac(k / 14.0 + t * 0.12);
					double a = p * TAU * 1.5 + t * 0.4 + line * Math.PI;
					m.at(Math.cos(a) * 0.75, 0.2 + p * (eye + 0.35) + Math.sin(t * 5 + k) * 0.03, Math.sin(a) * 0.75, 0.19, fade(p), line, k % 3 == 0 ? Sprite.NOTES : Sprite.NOTE);
					m.white = 0.15f;
				} else {
					double v = t * 0.8 + hash(i, 1), p = frac(v);
					double a = hash(i, (int) v) * TAU;
					m.at(Math.cos(a) * 0.82, hash((int) v, i) * (eye + 0.3), Math.sin(a) * 0.82, 0.11 * Math.sin(p * Math.PI), 1, hash(i, 2), Sprite.SPARK);
				}
			}
			case "swords" -> {
				// Six blades standing guard over a turning circle of runes.
				double turn = t * 0.9;
				if (i < 30) {
					int who = i / 5, part = i % 5;
					double a = turn + who * TAU / 6 - part * 0.09, bob = Math.sin(t * 2 + who * 1.3) * 0.09;
					if (part == 0) {
						m.at(Math.cos(a) * 0.95, eye * 0.66 + bob, Math.sin(a) * 0.95, 0.72, 1, 0, Sprite.SWORD);
						m.point(0, -1, 0);
					} else if (part == 1) {
						double b = turn + who * TAU / 6;
						m.at(Math.cos(b) * 0.95, eye * 0.66 + bob + 0.18, Math.sin(b) * 0.95, 0.11, 1, 1, Sprite.GEM);
					} else {
						m.at(Math.cos(a) * 0.95, eye * 0.66 + bob + 0.12, Math.sin(a) * 0.95, 0.24 - part * 0.035, 0.5 - part * 0.1, 0, Sprite.ORB);
					}
				} else if (i < 36) {
					int who = i - 30;
					double a = turn + who * TAU / 6, p = frac(t * 0.8 + who / 6.0);
					m.at(Math.cos(a) * 0.95, eye * 0.66 + Math.sin(t * 2 + who * 1.3) * 0.09 + 0.3 - p * 0.6, Math.sin(a) * 0.95,
							0.16 * Math.sin(p * Math.PI), 1, 0, Sprite.SPARK);
					m.white = 0.9f;
				} else if (i < 100) {
					int ring = i < 68 ? 0 : 1, k = (i - 36) % 32;
					double a = TAU * k / 32 - turn * (ring == 0 ? 0.6 : -0.9), r = ring == 0 ? 1.08 : 0.72;
					m.at(Math.cos(a) * r, 0.06, Math.sin(a) * r, 0.085, 0.95, 1, Sprite.ORB);
				} else if (i < 108) {
					int k = i - 100;
					double a = TAU * k / 8 - turn * 0.6;
					m.at(Math.cos(a) * 0.9, 0.16 + Math.sin(t * 3 + k) * 0.03, Math.sin(a) * 0.9, 0.17, 1, 1,
							k % 3 == 0 ? Sprite.RUNE1 : k % 3 == 1 ? Sprite.RUNE2 : Sprite.RUNE3);
					m.white = (float) (0.5 * Math.max(0, Math.sin(t * 4 - k * 0.8)));
				} else if (i < 144) {
					// A six-pointed star drawn inside, as beads of light.
					int k = (i - 108) / 6;
					double f = ((i - 108) % 6) / 6.0;
					double a = TAU * k / 6 + turn * 0.9, b = a + TAU / 3;
					m.at(lerp(Math.cos(a), Math.cos(b), f) * 0.72, 0.06, lerp(Math.sin(a), Math.sin(b), f) * 0.72, 0.05, 0.85, 0.7, Sprite.ORB);
				} else {
					double v = t * 0.6 + hash(i, 1), p = frac(v);
					double a = hash(i, (int) v) * TAU;
					m.at(Math.cos(a) * 0.9, 0.1 + p * 1.1, Math.sin(a) * 0.9, 0.09 * (1 - p) + 0.02, fade(p), p, Sprite.SPARK);
				}
			}
			default -> m.at(0, eye, 0, 0, 0, 0, Sprite.ORB);
		}
	}

	private static double[] ringAt(double a, double lean, double tilt, double r, double height) {
		double x = Math.cos(a) * r, z = Math.sin(a) * r * Math.cos(tilt), y = Math.sin(a) * r * Math.sin(tilt);
		return new double[]{x * Math.cos(lean) - z * Math.sin(lean), height + y, x * Math.sin(lean) + z * Math.cos(lean)};
	}

	private static double[] boltAt(int bolt, int strike, int step, double eye) {
		double a = hash(bolt, strike / 3) * TAU + bolt * TAU / 5, p = step / 9.0;
		double jag = step == 0 || step >= 9 ? 0 : 0.26;
		double r = 0.82 - p * 0.3;
		return new double[]{Math.cos(a) * r + (hash(strike + step, bolt) - 0.5) * jag,
				0.07 + p * (eye + 0.35) * (0.7 + 0.3 * hash(strike, bolt)),
				Math.sin(a) * r + (hash(bolt, strike + step * 7) - 0.5) * jag};
	}

	/** The color of mote {@code i} with these settings, as RGB. */
	public static int color(int first, int second, boolean rainbow, Mote m, int i, int count, double t) {
		int rgb = rainbow ? java.awt.Color.HSBtoRGB((float) frac(t * 0.15 + (double) i / count), 0.75f, 1f) & 0xFFFFFF
				: dev.zenith.ui.Anim.lerpColor(0xFF000000 | first, 0xFF000000 | second, m.mix) & 0xFFFFFF;
		return m.white <= 0 ? rgb : dev.zenith.ui.Anim.lerpColor(0xFF000000 | rgb, 0xFFFFFFFF, m.white) & 0xFFFFFF;
	}
}
