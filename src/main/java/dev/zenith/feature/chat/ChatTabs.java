package dev.zenith.feature.chat;

import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.ChatChannel;
import dev.zenith.core.Feature;
import dev.zenith.core.Text;
import dev.zenith.mixin.ChatComponentAccess;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Theme;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;

import java.util.EnumSet;

/** Tabs over the open chat. A tab shows only its own chat, and what you type there is sent to it. */
public final class ChatTabs extends Feature {
	private enum Tab {
		ALL("All", null, ""), GLOBAL("Global", ChatChannel.GLOBAL, "/gc "), PARTY("Party", ChatChannel.PARTY, "/pc "),
		GUILD("Guild", ChatChannel.GUILD, "/guildchat "), INSTANCE("Instance", ChatChannel.INSTANCE, "/ic "),
		DIRECT("DMs", ChatChannel.DIRECT, "/r ");

		final String label, command;
		final ChatChannel channel;

		Tab(String label, ChatChannel channel, String command) {
			this.label = label;
			this.channel = channel;
			this.command = command;
		}
	}

	private static ChatTabs instance;
	private Tab tab = Tab.ALL;
	private final EnumSet<Tab> unread = EnumSet.noneOf(Tab.class);
	/** Whether the filter was in force last time, so switching the feature off brings hidden lines back. */
	private boolean filtering;

	public ChatTabs() {
		super("chatTabs", "Chat Tabs", "All, Global, Party, Guild, Instance and DM tabs over the chat. Typing in a tab sends to it.", Category.CHAT, false);
		instance = this;
	}

	@Override
	public void init() {
		Chat.listen(l -> {
			if (!enabled()) return;
			ChatChannel c = ChatChannel.of(l.text());
			for (Tab t : Tab.values()) if (t != Tab.ALL && t != Tab.GLOBAL && t.channel == c && tab != t) unread.add(t);
		});
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof ChatScreen)) return;
			ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> {
				if (enabled()) draw(g, s.height, mx, my);
			});
			ScreenMouseEvents.allowMouseClick(screen).register((s, click) -> !(enabled() && click.button() == 0 && click(s.height, click.x(), click.y())));
		});
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			boolean now = enabled() && tab != Tab.ALL;
			if (now != filtering) {
				filtering = now;
				refresh();
			}
		});
	}

	/** Whether the open tab keeps this line out of the chat. */
	public static boolean hides(Component message) {
		if (instance == null || !instance.enabled() || instance.tab == Tab.ALL) return false;
		return ChatChannel.of(Text.plain(message)) != instance.tab.channel;
	}

	/** What you typed, as the open tab sends it. */
	public static String send(String message) {
		if (instance == null || !instance.enabled() || message.isBlank() || message.startsWith("/")) return message;
		return instance.tab.command + message;
	}

	private static void refresh() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.gui == null) return;
		ChatComponent chat = mc.gui.getChat();
		((ChatComponentAccess) chat).zenith$refresh();
		chat.resetChatScroll();
	}

	/** The row sits just above where the open chat can reach. */
	private static int top(int screenHeight) {
		var options = Minecraft.getInstance().options;
		int chat = (int) Math.ceil(ChatComponent.getHeight(options.chatHeightFocused().get()) * options.chatScale().get());
		return Math.max(2, screenHeight - 40 - chat - 16);
	}

	private void draw(GuiGraphicsExtractor g, int height, int mx, int my) {
		Font font = Minecraft.getInstance().font;
		int x = 4, y = top(height);
		for (Tab t : Tab.values()) {
			int w = font.width(t.label) + 12;
			boolean over = Draw.inside(mx, my, x, y, w, 13), on = t == tab;
			Draw.round(g, x, y, w, 13, 4, on ? 0xE0181B24 : over ? 0xC0242833 : 0x90000000);
			if (on) Draw.rect(g, x + 4, y + 11, w - 8, 1, Theme.accent(x, y));
			Draw.text(g, font, t.label, x + 6, y + 3, on ? 0xFFFFFFFF : 0xFFA0A4B0);
			if (unread.contains(t)) Draw.circle(g, x + w - 3, y + 3, 2, 0xFFFF6B6B);
			x += w + 2;
		}
	}

	private boolean click(int height, double mx, double my) {
		Font font = Minecraft.getInstance().font;
		int x = 4, y = top(height);
		for (Tab t : Tab.values()) {
			int w = font.width(t.label) + 12;
			if (Draw.inside((int) mx, (int) my, x, y, w, 13)) {
				tab = t;
				unread.remove(t);
				filtering = tab != Tab.ALL;
				refresh();
				return true;
			}
			x += w + 2;
		}
		return false;
	}
}
