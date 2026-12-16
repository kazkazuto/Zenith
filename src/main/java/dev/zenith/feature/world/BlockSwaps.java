package dev.zenith.feature.world;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.setting.ActionSetting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Draws one block as another, only on your screen. Each swap says where it applies, so the Crypts can be deepslate
 * while the End stays as it is.
 */
public final class BlockSwaps extends Feature {
	public enum Where {
		EVERYWHERE("Everywhere", null), HUB("Hub", Area.Place.HUB), CRYPTS("Crypts", Area.Place.CRYPTS), END("End", Area.Place.END),
		VOID("Void Sepulture", Area.Place.VOID_SEPULTURE), DUNGEON("Dungeons", Area.Place.DUNGEON), RIFT("Rift", Area.Place.RIFT),
		OTHER("Anywhere else", Area.Place.UNKNOWN);

		public final String label;
		private final Area.Place place;

		Where(String label, Area.Place place) {
			this.label = label;
			this.place = place;
		}
	}

	public static final class Swap {
		public String from = "minecraft:stone", to = "minecraft:deepslate";
		public Where where = Where.EVERYWHERE;
		public boolean on = true;
	}

	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("blockswaps.json");
	private static BlockSwaps instance;

	private final List<Swap> swaps = new ArrayList<>();
	/** What's swapped right now. Chunks are built off the main thread, so it's replaced, never changed. */
	private volatile Map<Block, Block> live = Map.of();

	public BlockSwaps() {
		super("blockSwaps", "Block Swaps", "Show one block as another, per area. Only you see it.", Category.WORLD, true);
		add(new ActionSetting("edit", "Swaps", "Pick the blocks and where each one applies.", "Edit", () -> {
			Minecraft mc = Minecraft.getInstance();
			mc.setScreen(new BlockSwapScreen(mc.screen, this));
		}));
		instance = this;
	}

	@Override
	public void init() {
		load();
		// Follows the area and the switch.
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.level != null) apply();
		});
	}

	List<Swap> swaps() {
		return swaps;
	}

	static Block block(String id) {
		Identifier key = Identifier.tryParse(id);
		return key == null || !BuiltInRegistries.BLOCK.containsKey(key) ? null : BuiltInRegistries.BLOCK.getValue(key);
	}

	/** Works out what applies here and redraws the world when that changes. */
	void apply() {
		Map<Block, Block> now = new IdentityHashMap<>();
		if (enabled()) {
			Area.Place here = Area.place();
			// An area's own swap wins over an everywhere one for the same block.
			for (boolean specific : new boolean[]{true, false}) {
				for (Swap s : swaps) {
					if (!s.on || (s.where != Where.EVERYWHERE) != specific || specific && s.where.place != here) continue;
					Block from = block(s.from), to = block(s.to);
					if (from != null && to != null && from != to) now.putIfAbsent(from, to);
				}
			}
		}
		if (now.equals(live)) return;
		live = now;
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != null) mc.levelRenderer.allChanged();
	}

	/** The state to draw in place of {@code state}. */
	public static BlockState swapped(BlockState state) {
		if (instance == null) return state;
		Map<Block, Block> map = instance.live;
		if (map.isEmpty()) return state;
		Block to = map.get(state.getBlock());
		return to == null ? state : to.withPropertiesOf(state);
	}

	private void load() {
		if (!Files.exists(FILE)) return;
		try {
			List<Swap> saved = new Gson().fromJson(Files.readString(FILE), new TypeToken<List<Swap>>() {
			}.getType());
			if (saved != null) saved.stream().filter(s -> s.where != null).forEach(swaps::add);
		} catch (IOException | RuntimeException e) {
			dev.zenith.Zenith.LOG.warn("Couldn't read {}", FILE, e);
		}
	}

	void save() {
		try {
			Files.createDirectories(FILE.getParent());
			Files.writeString(FILE, new Gson().toJson(swaps));
		} catch (IOException e) {
			dev.zenith.Zenith.LOG.warn("Couldn't save {}", FILE, e);
		}
	}
}
