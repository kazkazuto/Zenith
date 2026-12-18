package dev.zenith.feature.chat;

import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Feature;
import dev.zenith.core.Text;
import dev.zenith.mixin.ChatComponentAccess;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.IntSetting;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.network.chat.Component;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/** Combines recent matching server chat messages. */
public final class ChatStack extends Feature {
	private static final Pattern COOLDOWN_SECONDS = Pattern.compile("[\\d.]+s");
	private final BoolSetting every = add(new BoolSetting("every", "Stack any repeat", "Stack repeated messages and ability notices.", true));
	private final BoolSetting hideAbility = add(new BoolSetting("hideAbility", "Hide ability messages", "Hide cooldown and \"found nothing\" messages instead of stacking them.", false));
	private final IntSetting window = add(new IntSetting("window", "Stacking window",
			"Maximum time between matching messages, even if other chat appears between them.", 10, 1, 60, " s"));
	private final Map<GuiMessage, Stack> stacks = new IdentityHashMap<>();
	private int joinedAt;

	private record Stack(String key, int count) {}

	public ChatStack() {
		super("chatStack", "Stack Messages", "Recent repeats become one line with a count.", Category.CHAT, true);
	}

	@Override
	public void init() {
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
			joinedAt = client.gui.getGuiTicks();
			stacks.clear();
		});
		Chat.after(this::stack);
	}

	private boolean stack(Chat.Line line) {
		String text = line.text();
		if (!enabled() || text.length() < 3) return false;
		boolean ability = isAbility(text);
		if (ability && hideAbility.on()) return true;
		if (!ability && (!every.on() || text.chars().noneMatch(Character::isLetterOrDigit))) return false;

		String key = key(text);
		var gui = Minecraft.getInstance().gui;
		var chat = gui.getChat();
		var access = (ChatComponentAccess) chat;
		var messages = access.zenith$messages();
		int oldest = Math.max(joinedAt, gui.getGuiTicks() - window.get() * 20);

		for (int i = 0; i < messages.size(); i++) {
			GuiMessage previous = messages.get(i);
			if (previous.addedTime() < oldest) break;
			if (previous.source() != GuiMessageSource.SYSTEM_SERVER) continue;
			Stack existing = stacks.get(previous);
			String previousKey = existing == null ? key(Text.plain(previous.content())) : existing.key();
			if (!key.equals(previousKey)) continue;

			int count = existing == null ? 2 : existing.count() + 1;
			String suffix = " (x" + count + ")";
			var replacement = Component.empty().append(line.component())
					.append(Component.literal(suffix).withStyle(ChatFormatting.GRAY));
			messages.remove(i);
			access.zenith$refresh();
			GuiMessage head = messages.isEmpty() ? null : messages.getFirst();
			chat.addServerSystemMessage(replacement);
			stacks.keySet().retainAll(messages);
			if (!messages.isEmpty()) {
				GuiMessage added = messages.getFirst();
				// Chat formatters can wrap the component while inserting it.
				if (added != head && added.source() == GuiMessageSource.SYSTEM_SERVER
						&& Text.plain(added.content()).endsWith(suffix)) {
					stacks.put(added, new Stack(key, count));
				}
			}
			return true;
		}
		return false;
	}

	private static boolean isAbility(String text) {
		return text.startsWith("This ability is on cooldown") || text.equals("Salvation found nothing in its path.");
	}

	private static String key(String text) {
		return isAbility(text) ? COOLDOWN_SECONDS.matcher(text).replaceAll("") : text;
	}
}
