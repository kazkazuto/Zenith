package dev.zenith.core;

import java.util.regex.Pattern;

/** Which chat a line belongs to, told by how the server begins it. */
public enum ChatChannel {
	GLOBAL, PARTY, GUILD, INSTANCE, DIRECT, OTHER;

	/** "[DRAGON] Name ♲: hi" or "Name: hi". Bracketed words that aren't ranks are the server talking. */
	private static final Pattern PLAYER = Pattern.compile(
			"^(?:\\[(?!(?i:NPC|BOSS|STATUE|CLICK|IMPORTANT|PUNISH|ECONOMY|ZENITH|DEBUG)\\])[^\\]]{1,16}\\]\\s+[^:\\[\\]]{1,32}|\\w{3,16}(?: [^\\w\\s:]{1,3})?): .*", Pattern.DOTALL);

	public static ChatChannel of(String plain) {
		String t = plain.strip();
		if (t.startsWith("Party > ")) return PARTY;
		if (t.startsWith("Guild > ")) return GUILD;
		if (t.startsWith("Instance > ")) return INSTANCE;
		if ((t.startsWith("From ") || t.startsWith("To ")) && t.matches("(?s)(?:From|To) [^:]{1,40}: .*")) return DIRECT;
		return PLAYER.matcher(t).matches() ? GLOBAL : OTHER;
	}
}
