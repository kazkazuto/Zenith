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
			float t = Util.getMillis() / 1000f * Config.get().gradientSpeed * 2.2f;
			int s = 0;
			while (s < n) {
				if (Character.isWhitespace(cps.get(s))) {
					s++;
					continue;
				}
				int e = s;
				while (e < n && !Character.isWhitespace(cps.get(e))) e++;
				recolor(styles, out, s, e, t);
				s = e;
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
			float p = ((k + t) % m + m) % m;
			int a = (int) p;
			float f = p - a;
			int ca = col[mirror(a, len)], cb = col[mirror((a + 1) % m, len)];
			out[s + k] = in.get(s + k).withColor(TextColor.fromRgb(lerp(ca, cb, f)));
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
