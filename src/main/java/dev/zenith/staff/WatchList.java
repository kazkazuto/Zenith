package dev.zenith.staff;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.zenith.Config;
import dev.zenith.core.Chat;
import dev.zenith.core.Staff;
import dev.zenith.core.Text;
import dev.zenith.feature.PlayerEsp;
import dev.zenith.ui.Theme;
import dev.zenith.ui.Toasts;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Players to keep an eye on: {@code /watch add <player> [note]} (or Watch in the punish menu) puts someone on the
 * list, and from then on they carry a red ⚠ in the tab list, over their head and after their chat lines, you're told
 * when they join or leave your server, and server lines naming them are flagged. Kept on this computer.
 */
public final class WatchList {
	public static final String MARK = " ⚠";
	private static final Pattern WORD = Pattern.compile("\\w{3,16}");
	/** Note by lowercase name. */
	private static final Map<String, String> LIST = new TreeMap<>();
	private static Set<String> online = new HashSet<>();
	private static int ticks;

	private WatchList() {
	}

	public static void init() {
		load();
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> online = new HashSet<>());
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.level == null || mc.getConnection() == null || ++ticks % 20 != 0) return;
			Set<String> now = new HashSet<>();
			for (var p : mc.getConnection().getOnlinePlayers()) now.add(p.getProfile().name().toLowerCase(Locale.ROOT));
			if (on() && Config.get().staffWatchJoins && !online.isEmpty()) {
				for (String n : now) if (!online.contains(n) && LIST.containsKey(n)) came(n, true);
				for (String n : online) if (!now.contains(n) && LIST.containsKey(n)) came(n, false);
			}
			online = now;
		});
		ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> {
			if (overlay || !on() || LIST.isEmpty() || !Config.get().staffWatchChat) return message;
			String plain = Text.plain(message);
			Chat.Speaker who = Chat.speaker(plain);
			String hit = who != null ? (watched(who.name()) ? who.name() : null) : namedIn(plain);
			if (hit == null) return message;
			return Component.empty().append(message).append(Component.literal(MARK).withStyle(Style.EMPTY.withColor(0xFF5555)
					.withHoverEvent(new HoverEvent.ShowText(Component.literal("Watched: " + note(hit))))));
		});
	}

	static boolean on() {
		return Config.get().staffWatch && Staff.is();
	}

	public static boolean watched(String name) {
		return name != null && LIST.containsKey(name.toLowerCase(Locale.ROOT));
	}

	/** Whether watched names should be marked in the tab list and over heads right now. */
	public static boolean marksNames() {
		return on() && !LIST.isEmpty();
	}

	public static String namedIn(String plain) {
		if (LIST.isEmpty()) return null;
		Matcher m = WORD.matcher(plain);
		while (m.find()) if (watched(m.group())) return m.group();
		return null;
	}

	public static String note(String name) {
		String n = LIST.getOrDefault(name.toLowerCase(Locale.ROOT), "");
		return n.isEmpty() ? name : name + ", " + n;
	}

	public static Map<String, String> all() {
		return Map.copyOf(LIST);
	}

	public static void toggle(String name) {
		if (watched(name)) remove(name);
		else add(name, "");
	}

	public static void add(String player, String note) {
		if (!player.matches("\\w{1,16}")) {
			PlayerEsp.say("§cThat isn't a player name.");
			return;
		}
		LIST.put(player.toLowerCase(Locale.ROOT), note.trim());
		save();
		PlayerEsp.say("§aWatching §f" + player + "§a." + (note.isBlank() ? "" : " §7" + note.trim()));
	}

	public static void remove(String player) {
		if (LIST.remove(player.toLowerCase(Locale.ROOT)) == null) {
			PlayerEsp.say("§c" + player + " isn't on the watch list.");
			return;
		}
		save();
		PlayerEsp.say("§7No longer watching §f" + player + "§7.");
	}

	public static void show() {
		if (LIST.isEmpty()) {
			PlayerEsp.say("§7The watch list is empty. §8/watch add <player> [note]");
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		mc.player.sendSystemMessage(Component.literal("§5[Zenith] §fWatching " + LIST.size()));
		for (var e : LIST.entrySet()) {
			boolean here = online.contains(e.getKey());
			mc.player.sendSystemMessage(Component.literal("  §f" + e.getKey() + (here ? " §aonline" : "") + (e.getValue().isEmpty() ? "" : " §7" + e.getValue()) + "  ")
					.append(button("§c[Punish]", "/punish " + e.getKey())).append(Component.literal(" ")).append(button("§7[Remove]", "/watch remove " + e.getKey())));
		}
	}

	static Component button(String text, String command) {
		return Component.literal(text).withStyle(Style.EMPTY.withClickEvent(new ClickEvent.RunCommand(command))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal(command))));
	}

	private static void came(String lower, boolean joined) {
		Toasts.show("§c⚠ §f" + lower + " §7" + (joined ? "joined" : "left"), joined ? Theme.BAD : 0xFF8A8A96);
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		String note = LIST.get(lower);
		Component line = Component.literal("§5[Zenith] §c⚠ §f" + lower + (joined ? " §7joined." : " §7left.") + (note == null || note.isEmpty() ? "" : " §8" + note));
		if (joined) line = Component.empty().append(line).append(Component.literal("  ")).append(button("§c[Punish]", "/punish " + lower))
				.append(Component.literal(" ")).append(button("§d[Teleport]", "/tp " + lower));
		mc.player.sendSystemMessage(line);
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("watchlist.json");
	}

	private static void load() {
		try {
			if (!Files.exists(file())) return;
			JsonObject o = JsonParser.parseString(Files.readString(file(), StandardCharsets.UTF_8)).getAsJsonObject();
			for (var e : o.entrySet()) LIST.put(e.getKey().toLowerCase(Locale.ROOT), e.getValue().isJsonPrimitive() ? e.getValue().getAsString() : "");
		} catch (Exception e) {
			dev.zenith.Zenith.LOG.warn("Couldn't read the watch list", e);
		}
	}

	private static void save() {
		JsonObject o = new JsonObject();
		LIST.forEach(o::addProperty);
		try {
			Files.createDirectories(file().getParent());
			Files.writeString(file(), new Gson().toJson(o), StandardCharsets.UTF_8);
		} catch (Exception e) {
			dev.zenith.Zenith.LOG.warn("Couldn't save the watch list", e);
		}
	}
}
