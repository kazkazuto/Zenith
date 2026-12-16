package dev.zenith.feature.chat;

import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Feature;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ChoiceSetting;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Toasts;
import net.minecraft.client.Minecraft;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A sound and a toast when someone sends you a private message. */
public final class MessageAlert extends Feature {
	private static final Pattern DM = Pattern.compile("^(From|To)\\s+(?:\\[[^\\]]{1,20}\\]\\s*)?(\\w{1,16})(?: [^\\w\\s]{1,3})*:\\s(.*)$");

	private final ChoiceSetting<ChatPing> sound = add(new ChoiceSetting<>("sound", "Sound", "Played when a private message comes in.", ChatPing.BELL));
	private final BoolSetting sent = add(new BoolSetting("sent", "Sent messages too", "Play the sound for the messages you send as well.", false));
	private final BoolSetting toast = add(new BoolSetting("toast", "Alert", "A pill at the top of the screen with who messaged you and what they said.", true));

	public MessageAlert() {
		super("messageAlert", "Private Message Alert", "A sound and an alert when someone messages you.", Category.CHAT, true);
		sound.preview(() -> sound.get().play());
	}

	@Override
	public void init() {
		Chat.listen(line -> {
			if (!enabled()) return;
			Matcher m = DM.matcher(line.text());
			if (!m.matches()) return;
			boolean to = m.group(1).equals("To");
			if (!to || sent.on()) sound.get().play();
			if (!to && toast.on()) Toasts.show("§d✉ §f" + m.group(2) + "§7: §f" + Draw.fit(Minecraft.getInstance().font, m.group(3), 200), 0xFFFF6BEF);
		});
	}
}
