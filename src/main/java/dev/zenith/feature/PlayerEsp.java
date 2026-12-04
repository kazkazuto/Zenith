package dev.zenith.feature;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.zenith.Config;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Outlines the players you pick, through walls, in one colour. Picked with /esp &lt;name&gt; (again to unpick),
 * everyone with /esp all, cleared with /esp off, listed with /esp. The outline is the game's own glowing-entity outline (MinecraftMixin
 * and EntityMixin), so it costs nothing extra to draw.
 */
public final class PlayerEsp {
	private PlayerEsp() {
	}

	/** Whether {@code entity} is a picked player, so it should glow. */
	public static boolean targets(Entity entity) {
		Config c = Config.get();
		if (!dev.zenith.core.Staff.is()) return false; // staff only
		if (!c.espEnabled || !c.espAll && c.espTargets.isEmpty() || !(entity instanceof Player p)) return false;
		if (p == Minecraft.getInstance().player) return false;
		String name = p.getGameProfile().name();
		// Everyone on the server's player list; NPCs, which are players too, aren't on it.
		if (c.espAll) {
			ClientPacketListener connection = Minecraft.getInstance().getConnection();
			return connection == null || connection.getPlayerInfo(p.getUUID()) != null;
		}
		for (String t : c.espTargets) {
			if (t.equalsIgnoreCase(name)) return true;
		}
		return false;
	}

	public static int color() {
		return Config.get().espColor & 0xFFFFFF;
	}

	/** Adds {@code name}, or removes it if it's already there; true when it's now tracked. */
	public static boolean toggle(String name) {
		List<String> list = Config.get().espTargets;
		boolean removed = list.removeIf(t -> t.equalsIgnoreCase(name));
		if (!removed) list.add(name);
		Config.save();
		return !removed;
	}

	public static void remove(String name) {
		Config.get().espTargets.removeIf(t -> t.equalsIgnoreCase(name));
		Config.save();
	}

	public static void clear() {
		Config.get().espTargets.clear();
		Config.get().espAll = false;
		Config.save();
	}

	public static void setAll(boolean on) {
		Config.get().espAll = on;
		Config.save();
	}

	private static List<String> suggestions() {
		List<String> names = online();
		names.add("all");
		names.add("off");
		return names;
	}

	/** The names in the tab list, for /esp's suggestions. */
	private static List<String> online() {
		List<String> names = new ArrayList<>();
		ClientPacketListener connection = Minecraft.getInstance().getConnection();
		if (connection == null) return names;
		for (PlayerInfo info : connection.getOnlinePlayers()) {
			String n = info.getProfile().name();
			if (n != null && n.matches("\\w{1,16}")) names.add(n);
		}
		return names;
	}

	public static void registerCommand(CommandDispatcher<FabricClientCommandSource> dispatcher) {
		dispatcher.register(ClientCommands.literal("esp")
				.requires(source -> dev.zenith.core.Staff.is())
				.executes(c -> {
					List<String> list = Config.get().espTargets;
					String off = Config.get().espEnabled ? "" : " §8(ESP is switched off in the menu)";
					if (Config.get().espAll) say("§7Highlighting §beveryone§7." + off);
					else say(list.isEmpty() ? "§7No players tracked. §f/esp <name>§7 to add one, §f/esp all§7 for everyone."
							: "§7Tracking §b" + String.join("§7, §b", list) + off);
					return 1;
				})
				.then(ClientCommands.literal("off").executes(c -> {
					int n = Config.get().espTargets.size();
					boolean all = Config.get().espAll;
					clear();
					say(n == 0 && !all ? "§7Nobody was tracked." : "§7ESP cleared" + (n > 0 ? " §8(" + n + " player" + (n == 1 ? "" : "s") + ")" : ""));
					return 1;
				}))
				.then(ClientCommands.literal("all").executes(c -> {
					boolean on = !Config.get().espAll;
					setAll(on);
					say(on ? "§7Highlighting §beveryone§7. §f/esp all§7 again or §f/esp off§7 to stop." : "§7Stopped highlighting everyone.");
					if (on && !Config.get().espEnabled) say("§8ESP is switched off in the menu, so nobody glows yet.");
					return 1;
				}))
				.then(ClientCommands.argument("player", StringArgumentType.word())
						.suggests((c, b) -> SharedSuggestionProvider.suggest(suggestions(), b))
						.executes(c -> {
							String name = StringArgumentType.getString(c, "player");
							// Kept in the tab list's own capitals when the player is online.
							for (String n : online()) if (n.equalsIgnoreCase(name)) name = n;
							boolean on = toggle(name);
							say(on ? "§7Now tracking §b" + name : "§7Stopped tracking §b" + name);
							if (on && !Config.get().espEnabled) say("§8ESP is switched off in the menu, so nobody glows yet.");
							return 1;
						})));
	}

	private static boolean middleHeld;

	/** Middle click a player in the world to add them to (or take them off) the ESP list. */
	public static void init() {
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			boolean down = mc.screen == null && mc.player != null
					&& org.lwjgl.glfw.GLFW.glfwGetMouseButton(mc.getWindow().handle(), org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_MIDDLE) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
			if (down && !middleHeld && dev.zenith.core.Staff.is() && mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult hit
					&& hit.getEntity() instanceof Player p && p != mc.player) {
				String name = p.getGameProfile().name();
				boolean on = toggle(name);
				say(on ? "§7Now tracking §b" + name : "§7Stopped tracking §b" + name);
				if (on && !Config.get().espEnabled) say("§8ESP is switched off in the menu, so nobody glows yet.");
			}
			middleHeld = down;
		});
	}

	public static void say(String text) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) mc.player.sendSystemMessage(Component.literal("§5[Zenith] §r" + text));
	}

	/** For the menu: the names, lower-cased for comparing. */
	public static boolean tracking(String name) {
		String n = name.toLowerCase(Locale.ROOT);
		return Config.get().espTargets.stream().anyMatch(t -> t.toLowerCase(Locale.ROOT).equals(n));
	}
}
