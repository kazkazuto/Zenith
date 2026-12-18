package dev.zenith.core;

import net.minecraft.client.Minecraft;

import java.util.UUID;

/** The author's own account: the scan commands that record data for the mod's built-in lists work only here. */
public final class Owner {
	private static final UUID ME = UUID.fromString("be538b66-cb0b-4454-a242-cfd7bde60d4e");

	private Owner() {
	}

	public static boolean is() {
		return Staff.force || ME.equals(Minecraft.getInstance().getUser().getProfileId());
	}
}
