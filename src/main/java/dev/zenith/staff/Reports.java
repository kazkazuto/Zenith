package dev.zenith.staff;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.zenith.Config;
import dev.zenith.core.Chat;
import dev.zenith.core.Staff;
import dev.zenith.ui.Toasts;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The report inbox: each report line the server sends becomes a card in chat (punish, teleport, done) and an entry in
 * the inbox ({@code /reports}); punishing the player from Zenith closes their reports. Open reports drop off after
 * three days. Kept on this computer.
 */
public final class Reports {
	/** One report: who reported whom, why, and when (epoch ms). */
	public record Report(int id, String reporter, String target, String reason, long at) {
	}

	/** The report line: "[Report] Steve reported Alex for flying", "Steve has reported Alex: macro". */
	public static final String DEFAULT_PATTERN = "(?i)^(?:\\[report\\]\\s*)?(?<reporter>\\w{1,16}) (?:has )?reported (?<target>\\w{1,16})(?:\\s*(?:for|:|-)\\s*(?<reason>.+?))?\\.?$";
	private static final long KEEP_MS = 3L * 24 * 60 * 60 * 1000;
	private static final List<Report> OPEN = new ArrayList<>();
	private static int nextId = 1;

	private Reports() {
	}

	public static void init() {
		load();
		Chat.hide(line -> {
			Config c = Config.get();
			if (!c.staffReports || !Staff.is()) return false;
			Report r = parse(line.text(), c.staffReportPattern);
			if (r == null) return false;
			r = new Report(nextId++, r.reporter(), r.target(), r.reason(), System.currentTimeMillis());
			OPEN.addFirst(r);
			save();
			card(r);
			if (c.staffReportsToast) Toasts.show("§eReport: §f" + r.target() + (r.reason().isEmpty() ? "" : " §7" + r.reason()), 0xFFFBBF24);
			return c.staffReportsHide;
		});
	}

	/** The report a line is, or null. */
	public static Report parse(String line, String regex) {
		try {
			Matcher m = Pattern.compile(regex).matcher(line.trim());
			if (!m.matches()) return null;
			String reporter = group(m, "reporter"), target = group(m, "target"), reason = group(m, "reason");
			if (target.isEmpty()) return null;
			return new Report(0, reporter.isEmpty() ? "someone" : reporter, target, reason, System.currentTimeMillis());
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	private static String group(Matcher m, String name) {
		try {
			String g = m.group(name);
			return g == null ? "" : g.trim();
		} catch (IllegalArgumentException noSuchGroup) {
			return "";
		}
	}

	private static void card(Report r) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		mc.player.sendSystemMessage(Component.literal("§5[Zenith] §cReport #" + r.id() + "  §f" + r.target() + " §7by " + r.reporter()
				+ (r.reason().isEmpty() ? "" : "\n§f" + r.reason())));
		mc.player.sendSystemMessage(Component.literal("  ").append(WatchList.button("§c[Punish]", "/punish " + r.target())).append(Component.literal(" "))
				.append(WatchList.button("§d[Teleport]", "/tp " + r.target())).append(Component.literal(" "))
				.append(WatchList.button("§a[Done]", "/reports done " + r.id())).append(Component.literal(" "))
				.append(WatchList.button("§7[Inbox]", "/reports")));
	}

	/** Every open report, newest first. */
	public static List<Report> open() {
		long now = System.currentTimeMillis();
		if (OPEN.removeIf(r -> now - r.at() > KEEP_MS)) save();
		return List.copyOf(OPEN);
	}

	public static void done(int id) {
		if (OPEN.removeIf(r -> r.id() == id)) save();
	}

	/** Punishing a player closes every open report on them. */
	public static void handled(String player) {
		if (OPEN.removeIf(r -> r.target().equalsIgnoreCase(player))) save();
	}

	public static void clear() {
		OPEN.clear();
		save();
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("reports.json");
	}

	private static void load() {
		try {
			if (!Files.exists(file())) return;
			JsonObject o = JsonParser.parseString(Files.readString(file(), StandardCharsets.UTF_8)).getAsJsonObject();
			nextId = o.has("next") ? o.get("next").getAsInt() : 1;
			for (var e : o.getAsJsonArray("open")) {
				JsonObject r = e.getAsJsonObject();
				OPEN.add(new Report(r.get("id").getAsInt(), r.get("reporter").getAsString(), r.get("target").getAsString(), r.get("reason").getAsString(), r.get("at").getAsLong()));
			}
		} catch (Exception e) {
			dev.zenith.Zenith.LOG.warn("Couldn't read the report inbox", e);
		}
	}

	private static void save() {
		JsonObject o = new JsonObject();
		o.addProperty("next", nextId);
		JsonArray a = new JsonArray();
		for (Report r : OPEN) {
			JsonObject j = new JsonObject();
			j.addProperty("id", r.id());
			j.addProperty("reporter", r.reporter());
			j.addProperty("target", r.target());
			j.addProperty("reason", r.reason());
			j.addProperty("at", r.at());
			a.add(j);
		}
		o.add("open", a);
		try {
			Files.createDirectories(file().getParent());
			Files.writeString(file(), new Gson().toJson(o), StandardCharsets.UTF_8);
		} catch (Exception e) {
			dev.zenith.Zenith.LOG.warn("Couldn't save the report inbox", e);
		}
	}
}
