package dev.zenith.feature.combat;

import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Feature;
import dev.zenith.setting.BoolSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.regex.Pattern;

/** A big warning when a dragon calls a fireball, or when the Golden Dragon tells everyone to stand still. */
public final class DragonAlerts extends Feature {
	private static final Pattern FIREBALL = Pattern.compile("^\\[BOSS] [\\w ]+ Dragon: .*\\bFIREBALL\\b");
	private static final Pattern STILL = Pattern.compile("^\\[BOSS] Golden Dragon: .*kill anyone who moves");

	private final BoolSetting fireball = add(new BoolSetting("fireball", "Fireball", "When any dragon shouts FIREBALL.", true));
	private final BoolSetting still = add(new BoolSetting("still", "Don't move", "When the Golden Dragon says to kill anyone who moves.", true));

	public DragonAlerts() {
		super("dragonAlerts", "Dragon Alerts", "Big warnings for a dragon's fireball and the Golden Dragon's \"don't move\".", Category.COMBAT, true);
	}

	@Override
	public void init() {
		Chat.listen(l -> {
			if (!enabled()) return;
			String line = l.text().strip();
			if (fireball.on() && FIREBALL.matcher(line).find()) warn("§cFIREBALL", "§7watch out");
			else if (still.on() && STILL.matcher(line).find()) warn("§eDON'T MOVE", "§7stand still");
		});
	}

	private static void warn(String title, String under) {
		Minecraft mc = Minecraft.getInstance();
		mc.execute(() -> {
			if (mc.player == null) return;
			mc.player.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 1f, 1.8f);
			mc.gui.setTimes(0, 50, 10);
			mc.gui.setSubtitle(Component.literal(under));
			mc.gui.setTitle(Component.literal(title));
		});
	}
}
