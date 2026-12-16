package dev.zenith.feature.chat;

import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Feature;
import dev.zenith.core.Text;
import dev.zenith.mixin.ChatComponentAccess;
import dev.zenith.setting.BoolSetting;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;

import java.util.List;

/** A message that repeats straight after itself stays one line with a count, and ability cooldown spam is stacked or hidden. */
public final class ChatStack extends Feature {
	private final BoolSetting every = add(new BoolSetting("every", "Stack any repeat", "Stack every message repeated back to back, not just ability ones.", true));
	private final BoolSetting hideAbility = add(new BoolSetting("hideAbility", "Hide ability messages", "Hide cooldown and \"found nothing\" messages instead of stacking them.", false));
	private String lastKey = "", lastText = "";
	private int count;

	public ChatStack() {
		super("chatStack", "Stack Messages", "Repeated messages become one line with a count.", Category.CHAT, true);
	}

	@Override
	public void init() {
		Chat.after(line -> {
			if (!enabled() || line.text().length() < 3) return false;
			String text = line.text();
			boolean ability = text.startsWith("This ability is on cooldown") || text.equals("Salvation found nothing in its path.");
			if (ability && hideAbility.on()) return true;
			// Separator lines repeat on purpose.
			if (!ability && (!every.on() || text.chars().noneMatch(Character::isLetterOrDigit))) {
				lastKey = "";
				return false;
			}
			// The seconds left change every time; without them it's the same message.
			String key = ability ? text.replaceAll("[\\d.]+s", "") : text;
			if (key.equals(lastKey) && newestHas(lastText)) {
				count++;
				lastText = text;
				replaceNewest(line.component());
				return true;
			}
			lastKey = key;
			lastText = text;
			count = 1;
			return false;
		});
	}

	/** Whether the newest chat message is still the one being counted. */
	private static boolean newestHas(String text) {
		List<GuiMessage> all = ((ChatComponentAccess) Minecraft.getInstance().gui.getChat()).zenith$messages();
		return !all.isEmpty() && Text.plain(all.getFirst().content()).contains(text);
	}

	private void replaceNewest(Component message) {
		var chat = Minecraft.getInstance().gui.getChat();
		((ChatComponentAccess) chat).zenith$messages().removeFirst();
		((ChatComponentAccess) chat).zenith$refresh();
		chat.addServerSystemMessage(Component.empty().append(message).append(Component.literal(" (x" + count + ")").withStyle(ChatFormatting.GRAY)));
	}
}
