package dev.zenith.feature.rift;

import dev.zenith.feature.price.DropTable;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import java.util.ArrayList;
import java.util.Collections;
import java.util.regex.Pattern;

/** Restores reversed mob text while retaining the style of each character. */
public final class RiftNames {
	private static final Pattern REVERSED_LEVEL = Pattern.compile("(?i)\\]\\d+vL\\[");
	private static final Pattern NAMES = names();
	private record Letter(int codepoint, Style style) {}
	private RiftNames() {}
	private static Pattern names() {
		var names = new java.util.HashSet<String>();
		for (String group : DropTable.all().keySet()) names.add(group.substring(group.lastIndexOf('|') + 1));
		names.addAll(java.util.List.of("Zealot", "Zealot Bruiser", "Enderman", "Watcher", "Obsidian Defender", "Endstone Protector"));
		String alternatives = names.stream().sorted(java.util.Comparator.comparingInt(String::length).reversed())
				.map(s -> Pattern.quote(new StringBuilder(s).reverse().toString())).collect(java.util.stream.Collectors.joining("|"));
		return Pattern.compile("(?i)(?<![A-Za-z])(?:" + alternatives + ")(?![A-Za-z])");
	}
	public static Component restore(Component original) {
		var letters = new ArrayList<Letter>();
		var plain = new StringBuilder();
		net.minecraft.util.StringDecomposer.iterateFormatted(original, Style.EMPTY, (index, style, codepoint) -> {
			letters.add(new Letter(codepoint, style));
			plain.appendCodePoint(codepoint);
			return true;
		});
		String text = plain.toString();
		boolean whole = REVERSED_LEVEL.matcher(text).find();
		var matches = NAMES.matcher(text);
		if (!whole && !matches.find()) return original;
		if (whole) Collections.reverse(letters);
		else {
			matches.reset();
			while (matches.find()) Collections.reverse(letters.subList(text.codePointCount(0, matches.start()), text.codePointCount(0, matches.end())));
		}
		var result = Component.empty();
		for (Letter letter : letters) result.append(Component.literal(new String(Character.toChars(letter.codepoint()))).withStyle(letter.style()));
		return result;
	}
}
