package dev.zenith.staff;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

import java.util.Optional;
import java.util.regex.Pattern;

/** Chat text with its colours as § codes, and back to plain. */
public final class Colours {
	/** A colour or format code, "§c", or a hex colour written "§#ff5555". */
	private static final Pattern CODES = Pattern.compile("§(?:#[0-9a-fA-F]{6}|[0-9a-fk-orA-FK-OR])");

	private Colours() {
	}

	/** The line without its colour codes. */
	public static String plain(String line) {
		return CODES.matcher(line).replaceAll("");
	}

	/** The text as § codes and words, whether the server styled it or wrote the codes in, so colours survive. */
	public static String legacy(Component text) {
		StringBuilder out = new StringBuilder();
		text.visit((style, part) -> {
			out.append(codes(style)).append(part);
			return Optional.empty();
		}, Style.EMPTY);
		return out.toString();
	}

	private static String codes(Style style) {
		StringBuilder c = new StringBuilder();
		ChatFormatting f = style.getColor() == null ? null : ChatFormatting.getByName(style.getColor().serialize());
		if (f != null) c.append('§').append(f.getChar());
		else if (style.getColor() != null) c.append("§#").append(String.format("%06x", style.getColor().getValue() & 0xFFFFFF));
		if (style.isBold()) c.append("§l");
		return c.toString();
	}
}
