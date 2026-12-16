package dev.zenith.profile;

import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;

import java.util.List;

/**
 * {@code /zp <player>}: a player's DragSim profile, read from dragsim.co's public player API: skills, slayers,
 * dungeons and coins, and their inventory, armour, ender chest, storage, accessory bag, wardrobe and pets as item
 * grids with tooltips.
 */
public final class ProfileViewer {
	private ProfileViewer() {
	}

	public static void init() {
		ItemLooks.init();
		ItemScan.init();
		Catalog.init();
	}

	/** Opens a player's profile. */
	public static void show(String typed) {
		if (typed == null || !typed.matches("\\w{1,16}")) {
			dev.zenith.core.Say.say("§cThat isn't a player name.");
			return;
		}
		// A nicked staff member's real profile, when the nick list knows them.
		String real = dev.zenith.api.Ext.realName(typed);
		String name = real != null ? real : typed;
		dev.zenith.core.Say.say("§7Loading §f" + name + "§7's profile" + (real != null ? " (nicked as " + typed + ")" : "") + "…");
		Minecraft mc = Minecraft.getInstance();
		Http.json("/api/player/" + Http.encode(name) + "?mode=main").whenComplete((json, error) -> mc.execute(() -> {
			if (error != null || json == null || !json.isJsonObject() || !json.getAsJsonObject().has("profile")) {
				dev.zenith.core.Say.say("§cCouldn't load §f" + name + "§c's profile" + (error != null ? ": " + rootMessage(error) : "."));
				return;
			}
			JsonObject root = json.getAsJsonObject();
			// Remembered, so the command suggests this name next time even when they're not online.
			var searched = dev.zenith.Config.get().profileSearched;
			searched.removeIf(n -> n.equalsIgnoreCase(name));
			searched.add(0, name);
			while (searched.size() > 300) searched.remove(searched.size() - 1);
			dev.zenith.Config.save();
			net.minecraft.client.gui.screens.Screen custom = dev.zenith.api.Ext.profileScreen(name, root);
			mc.setScreen(custom != null ? custom : new ProfileScreen(name, root));
		}));
	}

	private static String rootMessage(Throwable t) {
		while (t.getCause() != null) t = t.getCause();
		String m = t.getMessage();
		return m == null ? t.getClass().getSimpleName() : m.contains("404") ? "no such player" : m;
	}
}
