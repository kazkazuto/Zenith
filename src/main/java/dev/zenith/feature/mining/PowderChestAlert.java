package dev.zenith.feature.mining;

import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Feature;
import dev.zenith.setting.BoolSetting;
import dev.zenith.ui.Toasts;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.regex.Pattern;

/** Says so when you uncover a powder chest, which is easy to mine straight past. */
public final class PowderChestAlert extends Feature {
	private static final Pattern FOUND = Pattern.compile("^You uncovered a (?:\\w+ )?Powder Chest!(?: \\(?x?\\d+\\)?)?$");

	private final BoolSetting title = add(new BoolSetting("title", "Big text", "\"POWDER CHEST\" across the screen, along with the pop-up.", true));
	private final BoolSetting sound = add(new BoolSetting("sound", "Sound", "A chime when one appears.", true)).preview(PowderChestAlert::chime);

	public PowderChestAlert() {
		super("powderChestAlert", "Powder Chest Alert", "Tells you when you uncover a Rift Powder Chest, in the rift and in wormholes. From Eclipse by StylerWKeys.", Category.MINING, true);
	}

	@Override
	public void init() {
		Chat.listen(l -> {
			if (enabled() && found(l.text().strip())) alert(Minecraft.getInstance());
		});
	}

	static boolean found(String line) {
		return FOUND.matcher(line).matches();
	}

	void alert(Minecraft mc) {
		if (mc.player == null) return;
		if (title.on()) {
			mc.gui.setTimes(0, 35, 10);
			mc.gui.setSubtitle(Component.empty());
			mc.gui.setTitle(Component.literal("§b§lPOWDER CHEST"));
		}
		Toasts.show("§bYou uncovered a powder chest", 0xFF6FD6FF);
		if (sound.on()) chime();
	}

	private static void chime() {
		var player = Minecraft.getInstance().player;
		if (player != null) player.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 1, 1.6f);
	}
}
