package dev.zenith.core;

import net.minecraft.client.Minecraft;

import java.util.Locale;
import java.util.Set;

/** DragSim staff, by account name: the staff tools (vanish status, macro checks) run for them alone. */
public final class Staff {
	private static final Set<String> NAMES = Set.of("dragsim", "fcxxv");

	private Staff() {
	}

	/** For the tests: counts as staff whatever the account. */
	public static boolean force;

	public static boolean is() {
		if (force) return true;
		Minecraft mc = Minecraft.getInstance();
		String me = mc.getUser() == null ? null : mc.getUser().getName();
		return me != null && NAMES.contains(me.toLowerCase(Locale.ROOT));
	}
}
