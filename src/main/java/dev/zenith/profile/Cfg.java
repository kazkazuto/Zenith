package dev.zenith.profile;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Where the profile viewer keeps its cache: config/zenith. */
final class Cfg {
	private Cfg() {
	}

	static Path dir() {
		return FabricLoader.getInstance().getConfigDir().resolve("zenith");
	}

	static JsonElement readJson(Path file) {
		try {
			if (!Files.exists(file)) return null;
			return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
		} catch (Exception e) {
			return null;
		}
	}

	static void writeJson(Path file, JsonElement json) {
		try {
			Files.createDirectories(file.getParent());
			Files.writeString(file, new Gson().toJson(json), StandardCharsets.UTF_8);
		} catch (Exception e) {
			dev.zenith.Zenith.LOG.debug("Couldn't save {}", file, e);
		}
	}
}
