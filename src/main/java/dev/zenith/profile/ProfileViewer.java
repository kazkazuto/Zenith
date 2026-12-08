package dev.zenith.profile;

import com.google.gson.JsonObject;
import dev.zenith.feature.PlayerEsp;
import net.minecraft.client.Minecraft;

import java.util.List;

/**
 * {@code /z <player>}: a player's DragSim profile, read from dragsim.co's public player API: skills, slayers,
 * dungeons and coins, and their inventory, armour, ender chest, storage, accessory bag, wardrobe and pets as item
 * grids with tooltips.
 */
public final class ProfileViewer {
	private ProfileViewer() {
	}

	public static void init() {
		ItemLooks.init();
		Catalog.init();
	}

	/** Opens a player's profile. */
	public static void show(String typed) {
		if (typed == null || !typed.matches("\\w{1,16}")) {
			PlayerEsp.say("§cThat isn't a player name.");
			return;
		}
		// A nicked staff member's real profile, when the nick list knows them.
		String real = dev.zenith.core.Staff.is() ? dev.zenith.staff.Nicks.realName(typed) : null;
		String name = real != null ? real : typed;
		PlayerEsp.say("§7Loading §f" + name + "§7's profile" + (real != null ? " (nicked as " + typed + ")" : "") + "…");
		Minecraft mc = Minecraft.getInstance();
		Http.json("/api/player/" + Http.encode(name) + "?mode=main").whenComplete((json, error) -> mc.execute(() -> {
			if (error != null || json == null || !json.isJsonObject() || !json.getAsJsonObject().has("profile")) {
				PlayerEsp.say("§cCouldn't load §f" + name + "§c's profile" + (error != null ? ": " + rootMessage(error) : "."));
				return;
			}
			JsonObject root = json.getAsJsonObject();
			boolean staff = dev.zenith.core.Staff.is() && dev.zenith.Config.get().staffProfilePunish;
			mc.setScreen(staff
					? new ProfileScreen(name, root, true, dev.zenith.staff.Punish.durations(), dev.zenith.staff.Punish.reasons(), dev.zenith.staff.Punish.banRules(), dev.zenith.staff.Punish.muteRules())
					: new ProfileScreen(name, root, false, List.of(), List.of(), List.of(), List.of()));
		}));
	}

	private static String rootMessage(Throwable t) {
		while (t.getCause() != null) t = t.getCause();
		String m = t.getMessage();
		return m == null ? t.getClass().getSimpleName() : m.contains("404") ? "no such player" : m;
	}
}
