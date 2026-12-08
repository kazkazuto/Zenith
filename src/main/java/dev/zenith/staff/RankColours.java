package dev.zenith.staff;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.zenith.Config;
import dev.zenith.core.Chat;
import dev.zenith.core.Staff;
import dev.zenith.core.Text;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Util;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Staff names in chat take their rank's colour wherever a server line shows them: owner blue, admin red, manager
 * dark red, mod green, helper aqua, dev dark blue, bold. Who is staff comes from the rank in front of their own chat
 * lines and, for everyone on the tab list, from dragsim.co's player lookup (one a second, remembered for a day).
 */
public final class RankColours {
	private static final Map<String, Character> CODES = Map.of("OWNER", '9', "ADMIN", 'c', "MANAGER", '4', "MOD", '2', "MODERATOR", '2', "HELPER", 'b',
			"DEV", '1', "DEVELOPER", '1');
	private static final long KEEP_MS = 24 * 60 * 60_000L;

	record Known(String rank, long at) {
	}

	private static final Map<String, Known> KNOWN = new HashMap<>();
	private static Pattern staffNames;
	private static boolean dirty, asking;
	private static int ticks;

	private RankColours() {
	}

	/** A rank as written ("§6[MVP_PLUS]", "Mod") in one spelling: "MVP+", "MOD". */
	public static String key(String rank) {
		return rank == null ? "" : rank.replaceAll("§.", "").replaceAll("[\\[\\]]", "").trim().toUpperCase(Locale.ROOT).replace("_PLUS", "+").replace(" PLUS", "+");
	}

	/** The § colour code of a staff rank, or 0 when it isn't one. */
	public static char code(String rank) {
		Character c = CODES.get(key(rank));
		return c == null ? 0 : c;
	}

	/** The rank as a coloured tag, "§cADMIN", or null when it isn't a staff rank. */
	public static String tag(String rank) {
		char c = code(rank);
		return c == 0 ? null : "§" + c + key(rank);
	}

	/** The rank a name was last seen or looked up with, or "". */
	public static String rankOf(String name) {
		Known k = KNOWN.get(name.toLowerCase(Locale.ROOT));
		return k == null ? "" : k.rank();
	}

	static boolean on() {
		return Config.get().staffRankColours && Staff.is();
	}

	public static void init() {
		load();
		// Ranks are learnt for every staff user (the lobby staff list needs them); only the recoloring follows the setting.
		Chat.listen(line -> {
			if (!Staff.is()) return;
			String t = line.text().trim();
			Matcher m = Pattern.compile("^(?:Staff\\s*>\\s*)?\\[([^\\]]{1,24})\\]\\s*(\\w{1,16})").matcher(t);
			if (m.find() && Chat.fromPlayer(t.replaceFirst("^Staff\\s*>\\s*", ""))) learn(m.group(2), m.group(1));
		});
		ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> {
			if (overlay || !on()) return message;
			Pattern names = staffNames();
			if (names == null) return message;
			String plain = Text.plain(message);
			if (!names.matcher(plain).find()) return message;
			return recolour(message, names, word -> style -> styled(style, rankOf(word)), Chat.speaker(plain) != null);
		});
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.level == null || !Staff.is()) return;
			if (++ticks % 20 == 0 && !asking) ask(mc);
			if (dirty && ticks % 600 == 0) save();
		});
	}

	static void learn(String name, String rank) {
		String key = key(rank);
		Known old = KNOWN.get(name.toLowerCase(Locale.ROOT));
		if (old != null && old.rank().equals(key) && System.currentTimeMillis() - old.at() < KEEP_MS / 2) return;
		KNOWN.put(name.toLowerCase(Locale.ROOT), new Known(key, System.currentTimeMillis()));
		staffNames = null;
		dirty = true;
	}

	private static Style styled(Style style, String rank) {
		ChatFormatting f = ChatFormatting.getByCode(code(rank));
		if (f == null) return style;
		return Config.get().staffRankBold ? style.withColor(f).withBold(true) : style.withColor(f);
	}

	private static Pattern staffNames() {
		if (staffNames != null) return staffNames;
		List<String> names = new ArrayList<>();
		for (var e : KNOWN.entrySet()) if (code(e.getValue().rank()) != 0) names.add(Pattern.quote(e.getKey()));
		staffNames = names.isEmpty() ? null : Pattern.compile("(?i)(?<![A-Za-z0-9_])(?:" + String.join("|", names) + ")(?![A-Za-z0-9_])");
		return staffNames;
	}

	/** Looks up the first player on the tab list whose rank isn't known (or is a day old) on dragsim.co. */
	private static void ask(Minecraft mc) {
		if (mc.getConnection() == null) return;
		long now = System.currentTimeMillis();
		for (var info : mc.getConnection().getOnlinePlayers()) {
			String typed = info.getProfile().name();
			if (typed == null || !typed.matches("\\w{3,16}")) continue;
			String real = Nicks.realName(typed);
			String name = real != null ? real : typed;
			Known k = KNOWN.get(name.toLowerCase(Locale.ROOT));
			if (k != null && now - k.at() < KEEP_MS) continue;
			asking = true;
			dev.zenith.profile.Http.json("/api/player/" + dev.zenith.profile.Http.encode(name) + "?mode=main").whenComplete((json, error) -> mc.execute(() -> {
				asking = false;
				if (error != null || json == null || !json.isJsonObject()) {
					KNOWN.put(name.toLowerCase(Locale.ROOT), new Known("", now - KEEP_MS + 60_000L));
					return;
				}
				JsonElement p = json.getAsJsonObject().get("player");
				JsonObject player = p != null && p.isJsonObject() ? p.getAsJsonObject() : new JsonObject();
				learn(name, player.has("rank") && player.get("rank").isJsonPrimitive() ? player.get("rank").getAsString() : "");
			}));
			return;
		}
	}

	/** Restyles each match of {@code words} (after the first colon in a player's line, so the sender is left as styled). */
	static Component recolour(Component message, Pattern words, Function<String, Function<Style, Style>> style, boolean afterColon) {
		MutableComponent out = Component.empty();
		boolean[] past = {!afterColon};
		message.visit((s, text) -> {
			int from = 0;
			if (!past[0]) {
				int c = text.indexOf(':');
				if (c < 0) {
					out.append(Component.literal(text).withStyle(s));
					return Optional.empty();
				}
				past[0] = true;
				from = c + 1;
				out.append(Component.literal(text.substring(0, from)).withStyle(s));
			}
			Matcher m = words.matcher(text);
			m.region(from, text.length());
			int at = from;
			while (m.find()) {
				if (m.start() > at) out.append(Component.literal(text.substring(at, m.start())).withStyle(s));
				out.append(Component.literal(m.group()).withStyle(style.apply(m.group()).apply(s)));
				at = m.end();
			}
			if (at < text.length()) out.append(Component.literal(text.substring(at)).withStyle(s));
			return Optional.empty();
		}, Style.EMPTY);
		return out;
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("ranks.json");
	}

	private static void load() {
		try {
			if (!Files.exists(file())) return;
			JsonObject o = JsonParser.parseString(Files.readString(file(), StandardCharsets.UTF_8)).getAsJsonObject();
			for (var e : o.entrySet()) {
				JsonObject k = e.getValue().getAsJsonObject();
				KNOWN.put(e.getKey(), new Known(k.get("rank").getAsString(), k.get("at").getAsLong()));
			}
		} catch (Exception e) {
			dev.zenith.Zenith.LOG.warn("Couldn't read known ranks", e);
		}
	}

	static void save() {
		dirty = false;
		JsonObject o = new JsonObject();
		KNOWN.forEach((n, k) -> {
			JsonObject j = new JsonObject();
			j.addProperty("rank", k.rank());
			j.addProperty("at", k.at());
			o.add(n, j);
		});
		try {
			Files.createDirectories(file().getParent());
			Files.writeString(file(), new Gson().toJson(o), StandardCharsets.UTF_8);
		} catch (Exception e) {
			dev.zenith.Zenith.LOG.warn("Couldn't save known ranks", e);
		}
	}
}
