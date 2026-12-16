package dev.zenith.feature.chat;

import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Feature;
import dev.zenith.feature.ChatFilter;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ChoiceSetting;
import dev.zenith.setting.TextSetting;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Toasts;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A sound, a toast and your name in gold when another player says it in chat. */
public final class NameMention extends Feature {
	private final BoolSetting highlight = add(new BoolSetting("highlight", "Highlight", "Your name in gold and bold in the message.", true));
	private final ChoiceSetting<ChatPing> sound = add(new ChoiceSetting<>("sound", "Sound", "Played when you're mentioned.", ChatPing.PLING));
	private final BoolSetting toast = add(new BoolSetting("toast", "Alert", "A pill at the top of the screen saying who mentioned you.", true));
	private final TextSetting others = add(new TextSetting("names", "Other names", "Nicknames that count as your name too, separated by commas.", "", 80));
	private long lastPing;

	public NameMention() {
		super("nameMention", "Name Mention Alert", "Get told when another player says your name in chat.", Category.CHAT, true);
		sound.preview(() -> sound.get().play());
	}

	@Override
	public void init() {
		Chat.listen(line -> {
			if (!enabled() || ChatFilter.hides(line.text()) || mentioned(line.text()) == null) return;
			long now = System.currentTimeMillis();
			if (now - lastPing < 1_000) return;
			lastPing = now;
			sound.get().play();
			if (toast.on()) Toasts.show("§e@ §f" + Draw.fit(Minecraft.getInstance().font, line.text(), 260), 0xFFFFC83D);
		});
		ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> {
			if (overlay || !enabled() || !highlight.on()) return message;
			Pattern names = mentioned(dev.zenith.core.Text.plain(message));
			return names == null ? message : highlighted(message, names);
		});
	}

	/** The pattern of your names when a line is another player saying one of them, else null. */
	private Pattern mentioned(String text) {
		if (!ChatFilter.isFromPlayer(text) || text.startsWith("From ") || text.startsWith("To ")) return null;
		int colon = text.indexOf(": ");
		if (colon < 0) return null;
		String me = Minecraft.getInstance().getUser().getName();
		// Your own messages: your name sits just before the colon.
		if (Pattern.compile("(?<!\\w)" + Pattern.quote(me) + "(?!\\w)").matcher(text.substring(0, colon)).find()) return null;
		StringBuilder names = new StringBuilder(Pattern.quote(me));
		for (String n : others.get().split(",")) if (!n.isBlank()) names.append('|').append(Pattern.quote(n.trim()));
		Pattern p = Pattern.compile("(?i)(?<!\\w)(?:" + names + ")(?!\\w)");
		return p.matcher(text.substring(colon + 2)).find() ? p : null;
	}

	/** The line with your names after the colon in gold and bold, every other piece styled as it was. */
	private static Component highlighted(Component message, Pattern names) {
		List<String> texts = new ArrayList<>();
		List<Style> styles = new ArrayList<>();
		message.visit((FormattedText.StyledContentConsumer<Void>) (style, s) -> {
			texts.add(s);
			styles.add(style);
			return Optional.empty();
		}, Style.EMPTY);
		MutableComponent out = Component.empty();
		boolean said = false;
		for (int i = 0; i < texts.size(); i++) {
			String s = texts.get(i);
			int from = 0;
			if (!said) {
				int colon = s.indexOf(':');
				if (colon < 0) {
					out.append(Component.literal(s).withStyle(styles.get(i)));
					continue;
				}
				said = true;
				out.append(Component.literal(s.substring(0, colon + 1)).withStyle(styles.get(i)));
				s = s.substring(colon + 1);
			}
			Matcher m = names.matcher(s);
			while (m.find()) {
				out.append(Component.literal(s.substring(from, m.start())).withStyle(styles.get(i)));
				out.append(Component.literal(m.group()).withStyle(styles.get(i).withColor(0xFFC83D).withBold(true)));
				from = m.end();
			}
			out.append(Component.literal(s.substring(from)).withStyle(styles.get(i)));
		}
		return out;
	}
}
