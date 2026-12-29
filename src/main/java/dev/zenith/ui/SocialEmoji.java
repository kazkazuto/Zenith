package dev.zenith.ui;

import dev.zenith.feature.EmojiArt;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The first five atlas entries also stand for the existing reaction codes. */
final class SocialEmoji {
	private static final Identifier ATLAS = Identifier.fromNamespaceAndPath("zenith", "textures/gui/friend_emoji.png");
	private static final Pattern SHORTCUT = Pattern.compile(":([a-zA-Z0-9_+-]{1,32}):");
	static final String[] NAMES = ("heart thumbsup joy bangbang question sob smile fire " +
			"slight_smile blush heart_eyes wink sunglasses star_struck laughing stuck_out_tongue " +
			"open_mouth neutral_face cry rage pleading_face dizzy_face sweat thumbsdown " +
			"skull star sparkles blue_heart purple_heart green_heart yellow_heart white_heart").split(" ");
	private static final int[] CODES = "❤👍😂‼❓😭😄🔥🙂😊😍😉😎🤩😆😛😮😐😢😡🥺😵😓👎💀⭐✨💙💜💚💛🤍".codePoints().toArray();
	private static final Map<Integer, Integer> IDS = new HashMap<>();
	private static final Map<String, String> ALIASES = new HashMap<>();
	static {
		for (int i = 0; i < CODES.length; i++) {
			IDS.put(CODES[i], i);
			ALIASES.put(NAMES[i], symbol(i));
		}
		IDS.put((int)'♥', 0);
		IDS.put((int)'❗', 3);
		ALIASES.put("+1", "👍");
		ALIASES.put("-1", "👎");
		ALIASES.put("exclamation", "❗");
	}

	static String symbol(int i) { return Character.toString(CODES[i]); }

	static String expand(String text) {
		return SHORTCUT.matcher(text).replaceAll(m -> {
			String key = m.group(1).toLowerCase(java.util.Locale.ROOT);
			String value = ALIASES.get(key);
			if (value == null) value = dev.zenith.feature.Emojis.lookup(key);
			return Matcher.quoteReplacement(value == null ? m.group() : value);
		});
	}

	static void icon(GuiGraphicsExtractor g, int i, int x, int y, int size) {
		g.blit(RenderPipelines.GUI_TEXTURED, ATLAS, x, y, i % 8 * 64f, i / 8 * 64f,
				size, size, 64, 64, 512, 256, 0xFFFFFFFF);
	}

	static int width(Font font, String text) { return draw(null, font, text, 0, 0, 0); }

	static int draw(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color) {
		int pos = x, start = 0;
		for (int i = 0; i < text.length();) {
			int cp = text.codePointAt(i), at = i;
			i += Character.charCount(cp);
			if (cp < 0x2000) continue;
			Integer icon = IDS.get(cp);
			if (icon == null && !EmojiArt.has(cp)) continue;
			String run = text.substring(start, at);
			if (g != null && !run.isEmpty()) Draw.text(g, font, run, pos, y, color);
			pos += font.width(run);
			if (g != null && icon != null) icon(g, icon, pos, y - 1, 10);
			else if (g != null) EmojiArt.draw(g, font, Character.toString(cp), pos + 1, y);
			pos += 11;
			if (i < text.length() && text.charAt(i) == '\uFE0F') i++;
			start = i;
		}
		String tail = text.substring(start);
		if (g != null && !tail.isEmpty()) Draw.text(g, font, tail, pos, y, color);
		return pos + font.width(tail) - x;
	}

	static int fitEnd(Font font, String text, int room) {
		int end = 0;
		while (end < text.length()) {
			int cp = text.codePointAt(end);
			int next = end + Character.charCount(cp);
			if (IDS.containsKey(cp) || cp >= 0x2000 && EmojiArt.has(cp)) {
				room -= 11;
				if (next < text.length() && text.charAt(next) == '\uFE0F') next++;
			} else room -= font.width(text.substring(end, next));
			if (room < 0) break;
			end = next;
		}
		return end;
	}

	static String fit(Font font, String text, int room) {
		if (width(font, text) <= room) return text;
		return text.substring(0, fitEnd(font, text, room - font.width("…"))) + "…";
	}
}
