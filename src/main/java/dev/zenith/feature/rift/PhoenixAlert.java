package dev.zenith.feature.rift;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.setting.IntSetting;
import dev.zenith.ui.Toasts;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/**
 * Says to switch to your Phoenix when the rift is about to close: its Rebirth refills the clock once a visit, so this
 * alerts once until you change world.
 */
public final class PhoenixAlert extends Feature {
	private final IntSetting at = add(new IntSetting("seconds", "Alert at", "How many seconds left on the rift's clock.", 10, 1, 30, "s"));
	private Object level;
	private boolean alerted;
	private int pings;

	public PhoenixAlert() {
		super("phoenixAlert", "Phoenix Alert", "Tells you to use your Phoenix just before the rift closes.", Category.RIFT, true);
	}

	@Override
	public void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.level != level) {
				level = mc.level;
				alerted = false;
				pings = 0;
			}
			if (mc.player == null) return;
			Rift.Clock c = Rift.clock();
			if (enabled() && !alerted && c != null && c.seconds() > 0 && c.seconds() <= at.get()) {
				alerted = true;
				pings = 30;
				mc.gui.setTimes(0, 50, 10);
				mc.gui.setSubtitle(Component.literal("§eThe rift closes in " + c.seconds() + "s"));
				mc.gui.setTitle(Component.literal("§6§lUSE PHOENIX"));
				Toasts.show("§6§lUse your Phoenix!", 0xFFFFA53D);
			}
			// Three pings, so it isn't missed in a fight.
			if (pings > 0 && pings-- % 10 == 0) mc.player.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 1f, 1.8f);
		});
	}
}
