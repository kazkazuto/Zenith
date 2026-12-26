package dev.zenith.feature.fx;

import java.util.function.UnaryOperator;

/** Japanese characters as brush strokes, in the order they're written, so they can be painted one stroke at a time. */
enum Kanji {
	// Each stroke is the way it ends (= firm, / flicked out thin, \ pressed and lifted, . a dab), then its points, -1 to 1.
	FIRE(".-.55,.25 -.42,-.1|/.58,.38 .45,.18 .28,.02|/0,.84 0,.2 -.2,-.32 -.74,-.8|\\.02,.12 .28,-.4 .8,-.8"),
	WATER("=0,.86 0,0 0,-.76 -.2,-.62|/-.72,.32 -.2,.34 -.36,-.15 -.8,-.58|/.62,.5 .34,.24 .08,.1|\\.05,.14 .35,-.3 .84,-.64"),
	WOOD("=-.74,.3 .74,.36|=0,.86 0,-.86|/-.02,.3 -.3,-.16 -.8,-.54|\\.02,.3 .3,-.16 .82,-.54"),
	METAL("/0,.92 -.3,.5 -.86,.18|\\0,.88 .34,.48 .88,.18|=-.32,.2 .32,.23|=-.52,-.12 .52,-.09|=0,.2 0,-.72|.-.44,-.3 -.28,-.54|/.46,-.28 .36,-.42 .26,-.56|=-.8,-.78 .8,-.74"),
	EARTH("=-.5,.18 .5,.22|=0,.8 0,-.68|=-.8,-.72 .8,-.68"),
	WIND("/-.54,.76 -.54,0 -.86,-.78|=-.54,.76 .5,.78 .5,0 .6,-.58 .84,-.76 .88,-.44|/.22,.56 0,.48 -.27,.44|=-.28,.22 -.25,-.15|=-.28,.22 .28,.24 .25,-.14|=-.25,-.13 .25,-.11|=0,.46 0,-.48|=-.36,-.52 .28,-.43|..18,-.28 .38,-.58"),
	THUNDER("=-.46,.86 .46,.88|.-.72,.64 -.82,.34|=-.72,.64 .76,.66 .64,.38|=0,.86 0,.14|.-.44,.44 -.22,.37|.-.46,.23 -.22,.16|..22,.46 .46,.37|..22,.25 .46,.16|=-.44,-.06 -.42,-.84|=-.44,-.06 .44,-.04 .42,-.84|=-.42,-.42 .42,-.41|=0,-.06 0,-.76|=-.42,-.78 .42,-.77"),
	DRAGON("=0,.96 0,.7|=-.5,.66 .5,.69|.-.27,.58 -.17,.38|/.29,.6 .22,.48 .14,.38|=-.72,.31 .72,.35|=-.42,.12 -.4,-.48|=-.42,.12 .42,.14 .4,-.46|=-.4,-.16 .4,-.15|=-.4,-.45 .4,-.44|=0,.12 0,-.7 .16,-.84 .7,-.84 .78,-.54"),
	LIGHT("=0,.88 0,.22|.-.52,.72 -.32,.4|/.54,.74 .42,.54 .28,.4|=-.78,.17 .78,.21|/-.2,.18 -.28,-.36 -.8,-.82|=.2,.18 .2,-.55 .34,-.74 .78,-.72 .82,-.4"),
	HEAVEN("=-.5,.62 .5,.65|=-.74,.12 .74,.16|/0,.62 -.12,-.1 -.8,-.82|\\.02,.12 .3,-.4 .84,-.82"),
	MOON("/-.4,.82 -.4,-.1 -.66,-.84|=-.4,.82 .46,.84 .46,-.8 .22,-.66|=-.38,.38 .44,.4|=-.4,-.03 .44,-.01"),
	POWER("=-.62,.32 .52,.38 .4,-.7 .12,-.58|/0,.86 -.06,.1 -.66,-.8");

	private final char[] ends;
	private final double[][][] strokes;

	Kanji(String written) {
		String[] all = written.split("\\|");
		ends = new char[all.length];
		strokes = new double[all.length][][];
		for (int i = 0; i < all.length; i++) {
			ends[i] = all[i].charAt(0);
			String[] points = all[i].substring(1).split(" ");
			strokes[i] = new double[points.length][];
			for (int k = 0; k < points.length; k++) {
				String[] xy = points[k].split(",");
				strokes[i][k] = new double[]{Double.parseDouble(xy[0]), Double.parseDouble(xy[1])};
			}
		}
	}

	/** Along a stroke: straight runs with their corners rounded off for flicked ones, and kept firm for the others. */
	private static double[] on(double[][] p, double s, boolean curved) {
		double total = 0;
		double[] far = new double[p.length];
		for (int i = 1; i < p.length; i++) far[i] = total += Math.hypot(p[i][0] - p[i - 1][0], p[i][1] - p[i - 1][1]);
		double at = Math.clamp(s, 0, 1) * total;
		int i = 0;
		while (i < p.length - 2 && at > far[i + 1]) i++;
		double q = (at - far[i]) / (far[i + 1] - far[i]);
		double[] a = p[i], b = p[i + 1];
		if (!curved || p.length < 3) return new double[]{a[0] + (b[0] - a[0]) * q, a[1] + (b[1] - a[1]) * q};
		double[] before = p[Math.max(0, i - 1)], after = p[Math.min(p.length - 1, i + 2)], out = new double[2];
		for (int k = 0; k < 2; k++) out[k] = 0.5 * (2 * a[k] + (b[k] - before[k]) * q + (2 * before[k] - 5 * a[k] + 4 * b[k] - after[k]) * q * q + (3 * a[k] - before[k] - 3 * b[k] + after[k]) * q * q * q);
		return out;
	}

	/** How hard the brush is pressed along a stroke. */
	private static double press(char end, double s) {
		double start = Math.sqrt(Math.min(1, s * 9 + 0.12));
		return switch (end) {
			case '/' -> start * (1.05 - 0.98 * Math.pow(s, 1.6));
			case '\\' -> s < 0.76 ? 0.42 + 0.95 * Math.pow(s / 0.76, 1.5) : 1.37 * Math.pow(Math.max(0, 1 - (s - 0.76) / 0.24), 0.8) + 0.03;
			case '.' -> 0.35 + 0.95 * Math.sin(Math.PI * Math.pow(s * 0.9 + 0.05, 1.5));
			default -> start * (1 - 0.22 * Math.sin(Math.PI * s)) * Math.sqrt(Math.min(1, (1 - s) * 9 + 0.25));
		};
	}

	/**
	 * Paints it at {@code size} (half its height) on the flat place {@code to} carries it to. {@code written} runs 0 to 1:
	 * how much has been painted so far.
	 */
	void paint(Glow g, UnaryOperator<double[]> to, double size, double thick, double written, int from, int ink) {
		int n = strokes.length;
		for (int i = 0; i < n; i++) {
			double done = Math.clamp(written * n - i, 0, 1);
			if (done <= 0) break;
			double[][] p = strokes[i];
			char end = ends[i];
			if (end != '=') {
				run(g, to, s -> on(p, s, true), end, 0, 1, done, 12, size, thick, from, ink);
				continue;
			}
			// Firm strokes turn sharply, each run overlapping the last so the corner is full; a short last one is a hook.
			double total = 0, so = 0;
			for (int k = 1; k < p.length; k++) total += Math.hypot(p[k][0] - p[k - 1][0], p[k][1] - p[k - 1][1]);
			for (int k = 1; k < p.length; k++) {
				double[] a = p[k - 1], b = p[k];
				double l = Math.hypot(b[0] - a[0], b[1] - a[1]), reach = thick / size * 0.3 / l, before = k > 1 ? reach : 0;
				boolean last = k == p.length - 1, hook = last && k > 1 && l < 0.42;
				double low = so / total, high = (so + l) / total;
				if (done > low) run(g, to, s -> {
					double q = -before + s * (1 + before + (last ? 0 : reach));
					return new double[]{a[0] + (b[0] - a[0]) * q, a[1] + (b[1] - a[1]) * q};
				}, hook ? 'h' : k > 1 ? last ? 'e' : 'm' : last ? '=' : 's', low, high, Math.min(1, (done - low) / (high - low)), hook ? 4 : 7, size, thick, from, ink);
				so += l;
			}
		}
	}

	private static void run(Glow g, UnaryOperator<double[]> to, Glow.Path path, char end, double low, double high, double done, int n, double size, double thick, int from, int ink) {
		double[][] left = new double[n + 1][], right = new double[n + 1][];
		int[] color = new int[n + 1];
		for (int i = 0; i <= n; i++) {
			double s = done * i / n;
			double[] a = path.at(Math.max(0, s - 0.03)), b = path.at(Math.min(1, s + 0.03)), p = path.at(s);
			double dx = b[0] - a[0], dy = b[1] - a[1], l = Math.max(1e-6, Math.hypot(dx, dy)), w = thick * 0.72 * switch (end) {
				case 'h' -> 1.05 - s;
				case 'm' -> 0.85;
				case 's' -> Math.min(0.85, press('=', Math.min(0.5, s)));
				case 'e' -> Math.min(0.9, press('=', Math.max(0.5, s)));
				default -> press(end, s);
			};
			double nx = -dy / l * w, ny = dx / l * w;
			left[i] = to.apply(new double[]{p[0] * size + nx, p[1] * size + ny, 0});
			right[i] = to.apply(new double[]{p[0] * size - nx, p[1] * size - ny, 0});
			color[i] = done < 1 && i > n - 2 ? from : ink;
		}
		g.band(left, right, color);
	}

	/** Where the brush is while it's being painted, or null between strokes. */
	double[] brush(double written, double size) {
		double at = written * strokes.length;
		int i = (int) at;
		if (i >= strokes.length) return null;
		double[] q = on(strokes[i], at - i, ends[i] != '=');
		return new double[]{q[0] * size, q[1] * size, 0};
	}
}
