package dev.zenith.arcade;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/** Everything the arcade keeps between sessions: best scores, the clicker's progress, the Wordle streak. */
public final class ArcadeData {
	public Map<String, Long> best = new HashMap<>();
	public Clicker clicker = new Clicker();
	public Wordle wordle = new Wordle();
	public int gardenLevel = 1;
	public long gardenEndless;

	public static final class Clicker {
		public double blocks, total, bestWin;
		public long clicks, spins;
		public Map<String, Integer> owned = new HashMap<>();
		public int pick, tier;
		public long lastSeen;
		public int bet = 10, reels = 3;
	}

	public static final class Wordle {
		public int played, won, streak, bestStreak;
		public int[] dist = new int[6];
		public String lastDay = "";
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static ArcadeData data;

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("arcade.json");
	}

	public static ArcadeData get() {
		if (data == null) {
			try {
				Path f = file();
				data = Files.exists(f) ? GSON.fromJson(Files.readString(f), ArcadeData.class) : null;
			} catch (Exception e) {
				data = null;
			}
			if (data == null) data = new ArcadeData();
			if (data.clicker == null) data.clicker = new Clicker();
			if (data.clicker.owned == null) data.clicker.owned = new HashMap<>();
			if (data.wordle == null) data.wordle = new Wordle();
			if (data.wordle.dist == null || data.wordle.dist.length != 6) data.wordle.dist = new int[6];
			if (data.best == null) data.best = new HashMap<>();
		}
		return data;
	}

	public static void save() {
		try {
			Files.createDirectories(file().getParent());
			Files.writeString(file(), GSON.toJson(get()));
		} catch (Exception ignored) {
		}
	}

	/** Records a score; true if it's a new best. */
	public static boolean score(String game, long score) {
		long old = get().best.getOrDefault(game, 0L);
		if (score > old) {
			get().best.put(game, score);
			save();
			return true;
		}
		return false;
	}

	public static long best(String game) {
		return get().best.getOrDefault(game, 0L);
	}
}
