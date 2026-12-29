package dev.zenith.feature;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import dev.zenith.Config;
import dev.zenith.Zenith;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Emojis in color, in Zenith's own font (Twemoji). The ones it doesn't have stay as the game draws them. */
public final class EmojiArt {
	private static final Set<Integer> HAVE = read();
	/** White and without a shadow, so the text's color doesn't tint them. */
	private static final Style ART = Style.EMPTY.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath(Zenith.ID, "emoji"))).withColor(0xFFFFFF).withShadowColor(0);

	private EmojiArt() {
	}

	private static Set<Integer> read() {
		Set<Integer> out = new HashSet<>();
		try (InputStream in = EmojiArt.class.getResourceAsStream("/assets/zenith/font/emoji.json")) {
			for (JsonElement row : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("providers").get(0).getAsJsonObject().getAsJsonArray("chars"))
				row.getAsString().codePoints().filter(c -> c != 0).forEach(out::add);
		} catch (Exception e) {
			Zenith.LOG.warn("Couldn't read the color emojis", e);
		}
		return out;
	}

	public static boolean has(int c) {
		return HAVE.contains(c);
	}

	/** Emojis the game would draw as symbols (a heart, crossed swords) are also stat icons, so those keep their color in chat. */
	private static boolean inChat(int c) {
		return c > 0x2000 && Character.isEmojiPresentation(c) && has(c);
	}

	private static Style art(Style s) {
		return s.withFont(ART.getFont()).withColor(0xFFFFFF).withShadowColor(0);
	}

	public static void draw(GuiGraphicsExtractor g, Font font, String emoji, int x, int y) {
		int c = emoji.codePointAt(0);
		g.text(font, Component.literal(has(c) ? Character.toString(c) : emoji).withStyle(has(c) ? ART : Style.EMPTY), x, y, 0xFFFFFFFF, false);
	}

	/** A chat line with its emojis in color, or the same line when it has none. */
	static Component chat(Component line) {
		if (!Config.get().emojiEnabled || line.getString().codePoints().noneMatch(EmojiArt::inChat)) return line;
		MutableComponent out = Component.empty();
		line.visit((style, text) -> {
			int from = 0;
			for (int i = 0; i < text.length(); ) {
				int c = text.codePointAt(i), next = i + Character.charCount(c);
				if (inChat(c)) {
					if (i > from) out.append(Component.literal(text.substring(from, i)).withStyle(style));
					out.append(Component.literal(text.substring(i, next)).withStyle(art(style)));
					if (next < text.length() && text.charAt(next) == '\uFE0F') next++;
					from = next;
				}
				i = next;
			}
			if (from < text.length()) out.append(Component.literal(text.substring(from)).withStyle(style));
			return Optional.empty();
		}, Style.EMPTY);
		return out;
	}

	/** What's typed in the chat box; null when there's nothing to color, so the game's own formatting stays. */
	static FormattedCharSequence typed(String text) {
		if (!Config.get().emojiEnabled || text.codePoints().noneMatch(c -> c > 0x2000 && has(c))) return null;
		List<FormattedCharSequence> parts = new ArrayList<>();
		text.codePoints().forEach(c -> parts.add(FormattedCharSequence.codepoint(c, c > 0x2000 && has(c) ? ART : Style.EMPTY)));
		return FormattedCharSequence.composite(parts);
	}
}
