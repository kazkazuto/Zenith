package dev.zenith.feature.rift;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.feature.ActivePet;
import dev.zenith.setting.IntSetting;
import dev.zenith.ui.Toasts;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/** One reminder a rift when no Goop has come out, for anyone without an autopet rule for it. */
public final class GoopPetAlert extends Feature {
	private static GoopPetAlert instance;
	private final IntSetting after = add(new IntSetting("seconds", "Alert after", "How long you're in the rift before it reminds you.", 60, 10, 600, "s"));
	private final Watch watch = new Watch();

	public GoopPetAlert() {
		super("goopPetAlert", "Goop Pet Alert", "Reminds you once, a minute into the rift, when your Goop pet isn't out. Handy without an autopet rule. From Eclipse by StylerWKeys.", Category.RIFT, false);
		instance = this;
	}

	public static boolean on() {
		return instance != null && instance.enabled();
	}

	@Override
	public void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.player == null) return;
			Rift.Clock c = Rift.clock();
			boolean due = watch.tick(c == null ? -1 : c.seconds(), System.currentTimeMillis(), after.get() * 1000L);
			if (!due || !enabled()) return;
			watch.done();
			if (!ActivePet.goopOut(mc)) alert(mc);
		});
	}

	public static void alert(Minecraft mc) {
		mc.gui.setTimes(0, 60, 10);
		mc.gui.setSubtitle(Component.literal("§7Summon it from §f/pet"));
		mc.gui.setTitle(Component.literal("§a§lNO GOOP PET"));
		Toasts.show("§aYour Goop pet isn't out", 0xFF55FF55);
		mc.player.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 1, 1.2f);
	}

	/** Times one rift by its clock, which goes on through a wormhole and back. */
	public static final class Watch {
		private long since, seen;
		private int left;
		private boolean done;

		/** @param seconds what's left on the rift's clock, below 0 when there is none */
		public boolean tick(int seconds, long now, long after) {
			if (seconds < 0) return false;
			// A higher clock, or a long time without one, is another rift.
			if (since == 0 || seconds > left + 30 || now - seen > 90_000) {
				since = now;
				done = false;
			}
			left = seconds;
			seen = now;
			return !done && now - since >= after;
		}

		public void done() {
			done = true;
		}
	}
}
