package dev.zenith.feature.chat;

import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.ChatChannel;
import dev.zenith.core.Feature;
import dev.zenith.core.Text;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ChoiceSetting;
import dev.zenith.setting.IntSetting;
import dev.zenith.setting.TextSetting;
import dev.zenith.ui.Hud;
import dev.zenith.ui.HudStyle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/** Extra chat boxes you can put anywhere, each showing only the lines you pick. */
public final class ChatWindows extends Feature {
	private enum Shows {
		PARTY, GUILD, DIRECT_MESSAGES, GLOBAL, INSTANCE, DROPS, ONLY_WORDS
	}

	/** Wrap once per width and font/language reload, only when the message is on screen. */
	private static final class Entry {
		final Component message;
		final long at;
		private Font font;
		private Language language;
		private int width;
		private List<FormattedCharSequence> wrapped;

		Entry(Component message, long at) {
			this.message = message;
			this.at = at;
		}

		List<FormattedCharSequence> wrap(Font font, int width) {
			if (this.font != font || this.width != width || language != Language.getInstance()) {
				wrapped = font.split(message, width);
				this.font = font;
				this.width = width;
				language = Language.getInstance();
			}
			return wrapped;
		}
	}

	/** How long a line stays with chat closed. */
	private static final long SHOWN_MS = 12_000;
	private static ChatWindows instance;

	private final List<Window> windows = new ArrayList<>();

	public ChatWindows() {
		super("chatWindows", "Chat Windows", "Up to three extra chat boxes, filtered how you like, anywhere on screen.", Category.CHAT, false);
		Shows[] first = {Shows.PARTY, Shows.GUILD, Shows.DIRECT_MESSAGES};
		for (int i = 0; i < 3; i++) windows.add(new Window(i + 1, i == 0, first[i]));
		instance = this;
	}

	@Override
	public void init() {
		for (Window w : windows) Hud.register(w);
		Chat.listen(l -> {
			if (!enabled()) return;
			for (Window w : windows) {
				if (!w.on.on() || !w.takes(l.text())) continue;
				w.lines.addLast(new Entry(dev.zenith.feature.ChatBadges.decorate(l.component()), Util.getMillis()));
				while (w.lines.size() > 50) w.lines.removeFirst();
			}
		});
	}

	/** Whether a window has asked for this line to stay out of the main chat. */
	public static boolean hides(Component message) {
		if (instance == null || !instance.enabled()) return false;
		String text = Text.plain(message);
		for (Window w : instance.windows) if (w.on.on() && w.hide.on() && w.takes(text)) return true;
		return false;
	}

	private final class Window implements Hud.PreparedElement {
		@Override
		public boolean switchedOn() {
			return enabled() && on.on();
		}

		final int number;
		final BoolSetting on, hide, keep;
		final ChoiceSetting<Shows> shows;
		final TextSetting words;
		final IntSetting rows, width;
		final Deque<Entry> lines = new ArrayDeque<>();

		Window(int number, boolean shown, Shows first) {
			this.number = number;
			String p = "w" + number, n = "Window " + number + ": ";
			on = add(new BoolSetting(p + "on", n + "on", "Show this box.", shown));
			shows = add(new ChoiceSetting<>(p + "shows", n + "shows", "Which chat it takes.", first));
			words = add(new TextSetting(p + "words", n + "words", "Lines with any of these too, separated by commas.", "", 120));
			hide = add(new BoolSetting(p + "hide", n + "hide from chat", "Keep its lines out of the main chat.", false));
			keep = add(new BoolSetting(p + "keep", n + "always visible", "Don't fade out while chat is closed.", false));
			rows = add(new IntSetting(p + "rows", n + "lines", "How tall it is.", 8, 2, 20, ""));
			width = add(new IntSetting(p + "width", n + "width", "How wide it is.", 220, 100, 400, "px"));
		}

		boolean takes(String text) {
			boolean wanted = switch (shows.get()) {
				case PARTY -> ChatChannel.of(text) == ChatChannel.PARTY;
				case GUILD -> ChatChannel.of(text) == ChatChannel.GUILD;
				case DIRECT_MESSAGES -> ChatChannel.of(text) == ChatChannel.DIRECT;
				case GLOBAL -> ChatChannel.of(text) == ChatChannel.GLOBAL;
				case INSTANCE -> ChatChannel.of(text) == ChatChannel.INSTANCE;
				case DROPS -> text.strip().matches("(?s)[A-Z][A-Z ]*DROP!.*");
				case ONLY_WORDS -> false;
			};
			if (wanted) return true;
			String lower = text.toLowerCase(Locale.ROOT);
			for (String word : words.get().split(",")) {
				if (!word.isBlank() && lower.contains(word.strip().toLowerCase(Locale.ROOT))) return true;
			}
			return false;
		}

		@Override
		public String id() {
			return "chatwindow" + number;
		}

		@Override
		public String name() {
			return "Chat window " + number;
		}

		@Override
		public float defaultX() {
			return .01f;
		}

		@Override
		public float defaultY() {
			return .04f + (number - 1) * .16f;
		}

		@Override
		public Hud.Layout prepare(boolean sample) {
			if (!sample && (!switchedOn() || lines.isEmpty())) return null;
			Minecraft mc = Minecraft.getInstance();
			Font font = mc.font;
			int w = width.get(), limit = rows.get();
			List<FormattedCharSequence> visible = new ArrayList<>(limit);
			if (sample) {
				visible.add(Component.literal("§8" + shows.display() + " chat").getVisualOrderText());
				visible.add(Component.literal("Lines appear here.").getVisualOrderText());
			} else {
				boolean fade = !(mc.screen instanceof ChatScreen) && !keep.on();
				long cutoff = Util.getMillis() - SHOWN_MS;
				if (fade && lines.getLast().at < cutoff) return null;
				// Walk backward only until the box is full, including partial multiline entries.
				var it = lines.descendingIterator();
				while (it.hasNext() && visible.size() < limit) {
					Entry entry = it.next();
					if (fade && entry.at < cutoff) break;
					var wrapped = entry.wrap(font, w - 8);
					for (int i = wrapped.size() - 1; i >= 0 && visible.size() < limit; i--) {
						visible.add(wrapped.get(i));
					}
				}
				Collections.reverse(visible);
			}
			if (visible.isEmpty()) return null;
			int h = visible.size() * 10 + 6;
			return new Hud.Layout(new int[]{w, h}, (g, x, y) -> {
				HudStyle.panel(g, x, y, w, h);
				int ly = y + 4;
				for (FormattedCharSequence line : visible) {
					g.text(font, line, x + 5, ly, 0xFFFFFFFF);
					ly += 10;
				}
			});
		}
	}
}
