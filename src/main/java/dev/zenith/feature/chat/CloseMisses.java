package dev.zenith.feature.chat;

import dev.zenith.Config;
import dev.zenith.core.*;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.DecimalSetting;

public final class CloseMisses extends Feature {
	private final DecimalSetting within = add(new DecimalSetting("within", "Counts as close (pts)",
			"Points above the winning threshold, from 0 to 50. Enter decimals such as 0.1. Invalid input keeps the last valid value.", 3, 0, 50));
	private final BoolSetting itemsOnly = add(new BoolSetting("itemsOnly", "Item misses only",
			"Hide Special Zealot and Goop mob misses. Successful rolls still show. Green item pills override the distance setting.", true));
	private long hiddenAt;
	private static CloseMisses instance;

	public static boolean active() { return instance != null && instance.enabled(); }

	public CloseMisses() {
		super("closeMisses", "Close Misses Only", "Filter missed loot rolls by distance from the winning threshold. Item pills override the distance. Hits and actual drops show.", Category.CHAT, false);
		instance = this;
	}

	public static Boolean choice(LootLines.Roll roll) {
		if (!roll.miss()) return null;
		for (Feature feature : Features.all()) {
			if (feature instanceof CloseMisses filter && filter.enabled()) {
				if (filter.itemsOnly.on() && roll.mob()) return Boolean.FALSE;
				return ChatPicks.get(Config.get().missPicks, roll.item());
			}
		}
		return null;
	}

	private record Pending(Chat.Line line, LootLines.Roll roll, long at) {}
	private Pending pending;

	@Override public void init() {
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.level == null) pending = null;
			else if (pending != null && System.currentTimeMillis() - pending.at() >= 300) finish(java.util.List.of());
		});
		Chat.hide(line -> {
			long now = System.currentTimeMillis();
			if (LootLines.followUp(line.text())) {
				if (pending != null && now - pending.at() < 300) return finish(LootLines.hover(line));
				return hiddenAt > 0 && now - hiddenAt < 300;
			}
			if (pending != null) finish(java.util.List.of());
			hiddenAt = 0;
			LootLines.Roll roll = LootLines.read(line);
			if (!filters(roll)) return false;
			Boolean debug = DebugMessages.choice(roll);
			Boolean pick = debug != null ? debug : explicitClose(roll) ? null : choice(roll);
			boolean hide = pick != null ? !pick : (line.grouped() || !awaitHover(roll)) && roll.far(within.get());
			if (hide) hiddenAt = now;
			return hide;
		});
		Chat.after(line -> {
			LootLines.Roll roll = LootLines.read(line);
			if (!filters(roll) || !awaitHover(roll) || DebugMessages.choice(roll) != null
					|| !explicitClose(roll) && choice(roll) != null) return false;
			pending = new Pending(line, roll, System.currentTimeMillis());
			return true;
		});
	}

	private boolean filters(LootLines.Roll roll) {
		return roll != null && (enabled() || explicitClose(roll));
	}

	private static boolean explicitClose(LootLines.Roll roll) {
		return LootPreferences.get(roll.item()).debugChoice() == LootPreferences.Debug.CLOSE;
	}

	private static boolean awaitHover(LootLines.Roll roll) {
		return roll.miss() && !roll.item().isEmpty() && !roll.exact() && Double.isFinite(roll.number());
	}

	/** The blue odds line can arrive separately from the roll it describes. */
	private boolean finish(java.util.List<String> hover) {
		Pending current = pending;
		pending = null;
		if (filters(current.roll()) && current.roll().withHover(hover).far(within.get())) return true;
		var mc = net.minecraft.client.Minecraft.getInstance();
		if (mc.level != null) mc.gui.getChat().addClientSystemMessage(current.line().component());
		return false;
	}
}
