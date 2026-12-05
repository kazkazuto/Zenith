package dev.zenith.feature;

import dev.zenith.Config;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Makes gradient names (a word whose letters each have a slightly different color, as the server sends them) flow.
 * Only the colors change as chat is drawn: the letters, font and size stay as they are.
 */
public final class GradientNames {
	/** A tag in brackets before a name: [+], [-], [MVP+], [DRAGON]. */
	private static final java.util.regex.Pattern TAG = java.util.regex.Pattern.compile("^\\[[^\\[\\]]{1,20}]$");
	/** A player name, maybe with the colon after it. */
	private static final java.util.regex.Pattern NAME = java.util.regex.Pattern.compile("^([A-Za-z0-9_]{3,16}):?$");
	/** Words that may come before the tags and name ("Guild > ", "From "). */
	private static final Set<String> PREFIX = Set.of("guild", "party", "co-op", "staff", "officer", "from", "to", ">");

	private static String text(List<Integer> cps, int s, int e) {
		StringBuilder b = new StringBuilder();
		for (int k = s; k < e; k++) b.appendCodePoint(cps.get(k));
		return b.toString();
	}

	private GradientNames() {
	}

	public static FormattedCharSequence animate(FormattedCharSequence line) {
		if (line == null || !Config.get().gradientNames) return line;
		return sink -> {
			List<Integer> idx = new ArrayList<>(), cps = new ArrayList<>();
			List<Style> styles = new ArrayList<>();
			line.accept((i, style, cp) -> {
				idx.add(i);
				styles.add(style);
				cps.add(cp);
				return true;
			});
			int n = cps.size();
			Style[] out = styles.toArray(new Style[0]);
			// The flow's phase: whole loops per second, the same for every name whatever its length.
			float t = (Util.getMillis() % 1_000_000L) / 1000f * Config.get().gradientSpeed * 0.12f * (Config.get().gradientReverse ? 1f : -1f);
			// The words of the line: the leading tags ([+], [MVP+], Guild >) and then the name are the only ones touched,
			// so counters and messages after the name ("(x2)") never animate.
			List<int[]> words = new ArrayList<>();
			int s0 = 0;
			while (s0 < n) {
				if (Character.isWhitespace(cps.get(s0))) {
					s0++;
					continue;
				}
				int e = s0;
				while (e < n && !Character.isWhitespace(cps.get(e))) e++;
				words.add(new int[]{s0, e});
				s0 = e;
			}
			for (int[] wd : words) {
				String word = text(cps, wd[0], wd[1]);
				if (TAG.matcher(word).matches()) {
					recolor(styles, out, wd[0], wd[1], t);
					continue;
				}
				if (PREFIX.contains(word.toLowerCase(java.util.Locale.ROOT))) continue;
				java.util.regex.Matcher m = NAME.matcher(word);
				if (m.matches()) recolor(styles, out, wd[0], wd[0] + m.group(1).length(), t);
				break;
			}
			for (int k = 0; k < n; k++) if (!sink.accept(idx.get(k), out[k], cps.get(k))) return false;
			return true;
		};
	}

	/** Recolors one word if its letters form a gradient: three or more colors, changing from letter to letter. */
	private static void recolor(List<Style> in, Style[] out, int s, int e, float t) {
		int len = e - s;
		if (len < 3) return;
		int[] col = new int[len];
		Set<Integer> distinct = new HashSet<>();
		int changes = 0;
		for (int k = 0; k < len; k++) {
			TextColor c = in.get(s + k).getColor();
			if (c == null) return;
			col[k] = c.getValue() & 0xFFFFFF;
			distinct.add(col[k]);
			if (k > 0 && col[k] != col[k - 1]) changes++;
		}
		if (distinct.size() < 3 || changes < (len - 1) * 0.6f) return;
		// The colors there and back again, so the flow loops without a jump.
		int m = len * 2 - 2;
		for (int k = 0; k < len; k++) {
			// Only the name's own colors are used, never blends of them: some server resource packs draw special
			// effects (big glowing pictures) for exact text colors, and a blended color can land on one.
			float p = ((k + t * m) % m + m) % m;
			int a = Math.round(p) % m;
			out[s + k] = in.get(s + k).withColor(TextColor.fromRgb(col[mirror(a, len)]));
		}
	}

	private static int mirror(int i, int len) {
		return i < len ? i : 2 * len - 2 - i;
	}

	private static int lerp(int a, int b, float f) {
		int r = (int) (((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * f);
		int g = (int) (((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * f);
		int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * f);
		return r << 16 | g << 8 | bl;
	}
}
