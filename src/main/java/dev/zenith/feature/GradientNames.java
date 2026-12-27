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

	/** The time the flow is at; the game's own clock. */
	static java.util.function.LongSupplier clock = Util::getMillis;

	private static String text(List<Integer> cps, int s, int e) {
		StringBuilder b = new StringBuilder();
		for (int k = s; k < e; k++) b.appendCodePoint(cps.get(k));
		return b.toString();
	}

	private GradientNames() {
	}

	public static FormattedCharSequence animate(FormattedCharSequence line) {
		return line == null || !Config.get().gradientNames ? line : preview(line);
	}

	/** Also used by the gradient editor independently of the chat animation switch. */
	public static FormattedCharSequence preview(FormattedCharSequence line) {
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
			float t = (clock.getAsLong() % 1_000_000L) / 1000f * Config.get().gradientSpeed * 0.12f * (Config.get().gradientReverse ? 1f : -1f);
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
			// The letters that flow: every gradient tag and the gradient name, taken together as one run of colors.
			List<Integer> flow = new ArrayList<>();
			for (int[] wd : words) {
				String word = text(cps, wd[0], wd[1]);
				if (TAG.matcher(word).matches()) {
					gather(styles, flow, wd[0], wd[1]);
					continue;
				}
				if (PREFIX.contains(word.toLowerCase(java.util.Locale.ROOT)) || word.equals(Badges.GLYPHS.get("staff"))) continue;
				java.util.regex.Matcher m = NAME.matcher(word);
				if (m.matches()) gather(styles, flow, wd[0], wd[0] + m.group(1).length());
				break;
			}
			recolor(styles, out, flow, t);
			for (int k = 0; k < n; k++) if (!sink.accept(idx.get(k), out[k], cps.get(k))) return false;
			return true;
		};
	}

	/** Adds one word's letters to the flow if they form a gradient: three or more colors, changing from letter to letter. */
	private static void gather(List<Style> in, List<Integer> flow, int s, int e) {
		int len = e - s;
		if (len < 3) return;
		Set<Integer> distinct = new HashSet<>();
		int changes = 0, last = 0;
		for (int k = 0; k < len; k++) {
			TextColor c = in.get(s + k).getColor();
			if (c == null) return;
			distinct.add(c.getValue() & 0xFFFFFF);
			if (k > 0 && c.getValue() != last) changes++;
			last = c.getValue();
		}
		if (distinct.size() < 3 || changes < (len - 1) * 0.6f) return;
		for (int k = s; k < e; k++) flow.add(k);
	}

	private static void recolor(List<Style> in, Style[] out, List<Integer> flow, float t) {
		int len = flow.size();
		if (len < 3) return;
		int[] col = new int[len];
		for (int k = 0; k < len; k++) col[k] = in.get(flow.get(k)).getColor().getValue() & 0xFFFFFF;
		int[] now = flowed(col, t);
		for (int k = 0; k < len; k++) out[flow.get(k)] = in.get(flow.get(k)).withColor(TextColor.fromRgb(now[k]));
	}

	/** A gradient's colors at this moment, flowing at {@code speed} (0 holds them as they came). */
	static int[] flow(int[] colors, int speed) {
		return flowed(colors, (clock.getAsLong() % 1_000_000L) / 1000f * speed * 0.12f * (Config.get().gradientReverse ? 1f : -1f));
	}

	private static int[] flowed(int[] col, float t) {
		int len = col.length;
		int[] out = new int[len];
		// The colors there and back again, so the flow loops without a jump.
		int m = len * 2 - 2;
		for (int k = 0; k < len; k++) {
			// Each letter slides between the name's neighboring colors rather than jumping from one to the next.
			float p = ((k + t * m) % m + m) % m;
			int a = (int) p;
			out[k] = plain(lerp(col[mirror(a % m, len)], col[mirror((a + 1) % m, len)], p - a));
		}
		return out;
	}

	private static int mirror(int i, int len) {
		return i < len ? i : 2 * len - 2 - i;
	}

	/**
	 * DragSim's resource pack draws pictures and effects for a few exact text colors, so a blend that lands on one is
	 * moved a shade off it (too little to see).
	 */
	private static int plain(int rgb) {
		int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
		boolean special = r == 249 && g >= 1 && g <= 3 && (g == 2 ? b <= 64 : g == 1 ? b == 250 || b == 251 : b == 0)
				|| r == 252 && g == 251 && b >= 250 && b <= 253
				|| r == 63 && g == 62 && (b == 62 || b == 63);
		return special ? rgb ^ 0x000400 : rgb;
	}

	private static int lerp(int a, int b, float f) {
		int r = Math.round(((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * f);
		int g = Math.round(((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * f);
		int bl = Math.round((a & 255) + ((b & 255) - (a & 255)) * f);
		return r << 16 | g << 8 | bl;
	}
}
