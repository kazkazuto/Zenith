package dev.zenith.core;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.zenith.Zenith;
import dev.zenith.setting.Setting;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Every settings-driven feature, and their values saved as config/zenith-features.json. */
public final class Features {
	private static final List<Feature> ALL = new ArrayList<>();

	/** What was read from the file, for settings added after loading. */
	private static JsonObject loaded = new JsonObject();

	private Features() {
	}

	public static <F extends Feature> F register(F feature) {
		ALL.add(feature);
		return feature;
	}

	public static List<Feature> all() {
		return Collections.unmodifiableList(ALL);
	}

	public static List<Feature> in(Category category) {
		return ALL.stream().filter(f -> f.category == category).toList();
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("zenith-features.json");
	}

	public static void load() {
		Path file = file();
		if (!Files.exists(file)) return;
		try (Reader r = Files.newBufferedReader(file)) {
			JsonObject root = JsonParser.parseReader(r).getAsJsonObject();
			if (root.get("emotes") instanceof JsonObject emotes) migrateEmotes(emotes);
			loaded = root;
			// The Protector's alert and waypoint were settings of its tracker; keep what was chosen.
			if (root.has("protectorStatus") && root.get("protectorStatus").isJsonObject()) {
				JsonObject old = root.getAsJsonObject("protectorStatus");
				for (String[] moved : new String[][]{{"alert", "protectorAlert"}, {"waypoint", "protectorWaypoint"}}) {
					if (root.has(moved[1]) || !old.has(moved[0])) continue;
					JsonObject o = new JsonObject();
					o.add("enabled", old.get(moved[0]));
					root.add(moved[1], o);
				}
			}
			for (Feature f : ALL) {
				if (!root.has(f.id) || !root.get(f.id).isJsonObject()) continue;
				JsonObject o = root.getAsJsonObject(f.id);
				if (o.has("enabled")) f.enabledSetting().load(o.get("enabled"));
				for (Setting<?> s : f.settings()) {
					JsonElement e = o.get(s.key);
					if (e != null) s.load(e);
				}
			}
		} catch (Exception e) {
			Zenith.LOG.warn("Couldn't read {}, using defaults", file, e);
		}
	}

	// Apply the multiplayer defaults once. Later opt-outs must survive a restart.
	static void migrateEmotes(JsonObject emotes) {
		if (emotes.has("sharingDefaultsApplied")) return;
		emotes.addProperty("share", true);
		emotes.addProperty("see", true);
		emotes.addProperty("sharingDefaultsApplied", true);
	}

	static void restore(Feature f, Setting<?> s) {
		if (!loaded.has(f.id) || !loaded.get(f.id).isJsonObject()) return;
		JsonElement e = loaded.getAsJsonObject(f.id).get(s.key);
		if (e != null) s.load(e);
	}

	public static void save() {
		JsonObject root = DragSimOnly.withReal(Features::snapshot);
		write(root);
	}

	private static JsonObject snapshot() {
		JsonObject root = new JsonObject();
		for (Feature f : ALL) {
			JsonObject o = new JsonObject();
			o.add("enabled", f.enabledSetting().save());
			if (f.id.equals("emotes")) o.addProperty("sharingDefaultsApplied", true);
			for (Setting<?> s : f.settings()) {
				JsonElement e = s.save();
				if (e != null && !e.isJsonNull()) o.add(s.key, e);
			}
			root.add(f.id, o);
		}
		return root;
	}

	private static void write(JsonObject root) {
		try {
			Files.createDirectories(file().getParent());
			try (Writer w = Files.newBufferedWriter(file())) {
				new GsonBuilder().setPrettyPrinting().create().toJson(root, w);
			}
		} catch (Exception e) {
			Zenith.LOG.warn("Couldn't save feature settings", e);
		}
	}
}
