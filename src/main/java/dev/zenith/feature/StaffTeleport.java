package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.core.Staff;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * Staff only: "/z tp add <name>" binds a player to the teleport key (set on the Staff page), and the key runs
 * "/tp <name>". The bound player can be forgotten when you change lobby.
 */
public final class StaffTeleport {
	private static boolean wasDown;
	private static ClientLevel lastLevel;

	private StaffTeleport() {
	}

	public static void set(String name) {
		Config.get().staffTpTarget = name;
		Config.save();
		PlayerEsp.say("§7Teleport key now goes to §b" + name + "§7. Press §f" + keyName() + "§7.");
	}

	public static void clear() {
		Config.get().staffTpTarget = "";
		Config.save();
	}

	public static String keyName() {
		int key = Config.get().staffTpKey.key;
		return key < 0 ? "the teleport key (set it on the Staff page)" : InputConstants.Type.KEYSYM.getOrCreate(key).getDisplayName().getString();
	}

	public static void tick(Minecraft mc) {
		Config c = Config.get();
		// A different world means a lobby change: forget the player, if that's wanted.
		if (mc.level != lastLevel) {
			if (lastLevel != null && mc.level != null && c.staffTpReset && !c.staffTpTarget.isEmpty()) {
				c.staffTpTarget = "";
				Config.save();
			}
			lastLevel = mc.level;
		}
		int key = c.staffTpKey.key;
		boolean down = key >= 0 && mc.screen == null && mc.getWindow() != null && InputConstants.isKeyDown(mc.getWindow(), key);
		if (down && !wasDown && Staff.is() && mc.getConnection() != null) {
			String target = c.staffTpTarget.trim();
			if (target.isEmpty()) PlayerEsp.say("§7Nobody's bound to the teleport key. §f/z tp add <name>§7 sets one.");
			else mc.getConnection().sendCommand("tp " + target);
		}
		wasDown = down;
	}
}
