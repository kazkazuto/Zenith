package dev.zenith.feature.chat;

import dev.zenith.Config;
import dev.zenith.core.*;
import dev.zenith.setting.BoolSetting;

/** Filters roll diagnostics without touching announcements or tracker listeners. */
public final class DebugMessages extends Feature {
	private final BoolSetting hideNeutral = add(new BoolSetting("hideNeutral", "Hide neutral item debug",
			"Hide debug rolls for gray items. Green always shows their debug and red always hides it. Actual drop announcements are unaffected.", false));
	private final BoolSetting itemsOnly = add(new BoolSetting("itemsOnly", "Item rolls only",
			"Hide Special Zealot and Goop mob hits and misses. Item rolls still follow their pills.", true));
	private long hiddenAt;

	public static boolean active() { return instance != null && instance.enabled(); }
	private static DebugMessages instance;
	public DebugMessages() {
		super("debugMessages", "Item Debug Messages", "Choose which items show debug rolls in chat. These choices take priority over other debug filters. Actual drops use Hide Useless Drops.", Category.CHAT, false);
		instance = this;
	}
	public static Boolean choice(LootLines.Roll roll) {
		if (!roll.item().isEmpty()) {
			switch (LootPreferences.get(roll.item()).debugChoice()) {
				case HIDE: return false;
				case HITS: return !roll.miss();
				case ALL: return true;
				case CLOSE: return roll.miss() ? null : Boolean.TRUE;
				case DEFAULT: break;
			}
		}
		if (instance != null && instance.enabled() && instance.itemsOnly.on() && roll.mob()) return Boolean.FALSE;
		return choice(roll.item());
	}
	private static Boolean choice(String item) {
		if (instance == null || !instance.enabled()) return null;
		Boolean pick = ChatPicks.get(Config.get().debugPicks, item);
		return pick != null ? pick : instance.hideNeutral.on() ? Boolean.FALSE : null;
	}
	@Override public void init() {
		Chat.hide(line -> {
			long now = System.currentTimeMillis();
			if (LootLines.followUp(line.text())) return hiddenAt > 0 && now - hiddenAt < 300;
			LootLines.Roll roll = LootLines.read(line.text());
			boolean hide = roll != null && Boolean.FALSE.equals(choice(roll));
			hiddenAt = hide ? now : 0;
			return hide;
		});
	}
}
