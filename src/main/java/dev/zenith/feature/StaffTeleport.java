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

	private static float keptYaw, keptPitch;

	/** Called as a position packet arrives: remembers where your head points. */
	public static void rememberLook(Minecraft mc) {
		if (mc.player == null) return;
		keptYaw = mc.player.getYRot();
		keptPitch = mc.player.getXRot();
	}

	/** Called once the packet is applied: puts your head back, so a teleport only moves you. */
	public static void restoreLook(Minecraft mc) {
		if (mc.player == null || !Staff.is() || !Config.get().staffTpNoRotate) return;
		if (Config.get().staffTpNoRotateVanished && !StaffTools.vanished()) return;
		mc.player.setYRot(keptYaw);
		mc.player.setXRot(keptPitch);
		mc.player.yRotO = keptYaw;
		mc.player.xRotO = keptPitch;
		mc.player.yHeadRot = keptYaw;
		mc.player.yHeadRotO = keptYaw;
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
