package dev.zenith.feature;

import com.google.common.hash.Hashing;
import dev.zenith.Config;
import dev.zenith.Zenith;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.StringDecomposer;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Cosmetic speaker markers only. A user's chosen badge has no bearing on their chat marker. */
public final class ChatBadges {
	private static final Set<String> ROSTER = load();
	private static final Pattern HEADER = Pattern.compile(
			"^\\s*(?:(?:Party|Guild|Instance|Staff|Officer|Co-op) > |From |To )?"
			+ "(\\[(?!(?i:NPC|BOSS|STATUE|CLICK|IMPORTANT|PUNISH|ECONOMY|ZENITH|DEBUG|Spy[^\\]]*)\\])[^\\]\\r\\n]{1,20}\\]\\s+)?"
			+ "([^:\\[\\]\\r\\n]{1,24}?)(?: [^\\w\\s:]{1,3})*:");
	private static final Pattern IGN = Pattern.compile("\\w{3,16}");

	private ChatBadges() {}

	private static Set<String> load() {
		try (var stream = ChatBadges.class.getResourceAsStream("/zenith-chat-badges.txt")) {
			if (stream != null) return new BufferedReader(new InputStreamReader(stream, StandardCharsets.US_ASCII))
					.lines().collect(Collectors.toUnmodifiableSet());
		} catch (IOException e) {
			Zenith.LOG.warn("Couldn't read chat badge roster", e);
		}
		return Set.of();
	}

	static boolean listed(String key) {
		return ROSTER.contains(Hashing.sha256().hashString(key, StandardCharsets.UTF_8).toString());
	}

	private static boolean speaker(String name) {
		if (!IGN.matcher(name).matches()) return false;
		var mc = Minecraft.getInstance();
		var info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(name);
		if (info != null) return listed(info.getProfile().id().toString().replace("-", ""));
		if (mc.getUser() != null && name.equalsIgnoreCase(mc.getUser().getName()))
			return listed(mc.getUser().getProfileId().toString().replace("-", ""));
		// Network-wide chat includes senders from other lobbies who aren't in the local tab list.
		return listed(name.toLowerCase(Locale.ROOT));
	}

	public static Component decorate(Component message) {
		String raw = message.getString();
		if (raw.indexOf(':') < 0) return dev.zenith.feature.chat.RngHighlight.decorate(message, raw);
		if (!Config.get().badges) return message;
		String text = raw.indexOf('§') < 0 ? raw : raw.replaceAll("§.", "");
		var header = HEADER.matcher(text);
		if (!header.find() || header.group(2).contains(Badges.GLYPHS.get("staff"))) return message;
		int nameStart = header.start(2);
		int start = header.start(1) < 0 ? nameStart : header.start(1);
		int[] pos = {0};
		String[] real = {header.group(2)};
		// Custom names carry the original IGN, including when the displayed name is someone else's.
		StringDecomposer.iterateFormatted(message, Style.EMPTY, (index, style, cp) -> {
			if (pos[0] == nameStart) {
				String original = CustomNames.originalName(style);
				if (original != null) real[0] = original;
				return false;
			}
			pos[0] += Character.charCount(cp);
			return true;
		});
		if (!speaker(real[0])) return message;

		// Insert before wrapping so the badge takes up space without changing chat history or copy text.
		var result = Component.empty();
		StringBuilder part = new StringBuilder();
		Style[] last = {Style.EMPTY};
		pos[0] = 0;
		StringDecomposer.iterateFormatted(message, Style.EMPTY, (index, style, cp) -> {
			if (pos[0] == start || !last[0].equals(style)) {
				if (!part.isEmpty()) result.append(Component.literal(part.toString()).setStyle(last[0]));
				part.setLength(0);
				last[0] = style;
			}
			if (pos[0] == start) result.append(Badges.mark("staff")).append(" ");
			part.appendCodePoint(cp);
			pos[0] += Character.charCount(cp);
			return true;
		});
		if (!part.isEmpty()) result.append(Component.literal(part.toString()).setStyle(last[0]));
		return result;
	}
}
