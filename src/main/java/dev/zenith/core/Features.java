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

	public static void save() {
		JsonObject root = new JsonObject();
		for (Feature f : ALL) {
			JsonObject o = new JsonObject();
			o.add("enabled", f.enabledSetting().save());
			for (Setting<?> s : f.settings()) {
				JsonElement e = s.save();
				if (e != null && !e.isJsonNull()) o.add(s.key, e);
			}
			root.add(f.id, o);
		}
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
