package dev.zenith.feature.chat;

import dev.zenith.core.Category;
import dev.zenith.core.Drops;
import dev.zenith.core.Feature;
import dev.zenith.core.Text;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;

/** Decorate at line wrapping time so copy, filters, stacking and loot parsing keep the server's original text. */
public final class RngHighlight extends Feature {
	private static final Pattern FIND = Pattern.compile("\\(\\+?[\\d,.]+%?\\s*(?:✯\\s*)?Magic Find\\)");
	private static RngHighlight instance;

	public RngHighlight() {
		super("rngHighlight", "Highlight RNG Drops", "Mark your Magic Find drops with gold stars and bold text in chat.", Category.CHAT, true);
	}

	@Override
	public void init() {
		instance = this;
	}

	public static Component decorate(Component message, String raw) {
		if (instance == null || !instance.enabled() || !raw.contains("Magic Find")) return message;
		String line = Text.plain(raw);
		if (!FIND.matcher(line).find() || Drops.tier(line).isEmpty() || Drops.parse(line) == null) return message;
		return Component.empty().append(Component.literal("✦ ").withColor(0xFFD05A))
				.append(message).append(Component.literal(" ✦").withColor(0xFFD05A))
				.withStyle(style -> style.withBold(true));
	}
}
