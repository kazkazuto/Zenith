package dev.zenith.feature.item;

import com.google.gson.Gson;
import dev.zenith.Zenith;
import dev.zenith.core.Text;
import dev.zenith.profile.ItemData;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/** Your Magical Power, read from the Accessory Bag in the DragSim menu and from the book at the Thaumaturgy NPC, and kept for each account. */
final class AccessoryPower {
	private static final Pattern POWER = Pattern.compile("(?i)^\\s*Magical Power:\\s*([\\d,]+)\\s*$"), HAVE = Pattern.compile("(?i)^\\s*Accessories:\\s*([\\d,]+)\\s*/\\s*([\\d,]+)\\s*$"),
			TIMES = Pattern.compile("(?i)^\\s*Multiplier:\\s*([\\d.,]+x)\\s*$");
	private static final ExecutorService DISK = Executors.newSingleThreadExecutor(run -> {
		Thread t = new Thread(run, "Zenith magical power");
		t.setDaemon(true);
		return t;
	});

	/** @param power 0 until it has been seen; {@code all} is 0 and {@code times} empty until the NPC's book was */
	record Seen(int power, int have, int all, String times) {
		static final Seen NONE = new Seen(0, 0, 0, "");
	}

	private Path file;
	Seen seen = Seen.NONE;

	void player(UUID uuid) {
		Path path = AccessoryBook.DIR.resolve("magical-power-" + uuid + ".json");
		if (path.equals(file)) return;
		file = path;
		seen = Seen.NONE;
		try {
			if (!Files.exists(path)) return;
			Seen saved = new Gson().fromJson(Files.readString(path), Seen.class);
			if (saved != null && saved.power > 0) seen = new Seen(saved.power, Math.max(0, saved.have), Math.max(0, saved.all), saved.times == null ? "" : saved.times);
		} catch (IOException | RuntimeException e) {
			Zenith.LOG.warn("Couldn't read your magical power", e);
		}
	}

	/** Looks for either item among a menu's own slots. */
	void read(AbstractContainerScreen<?> menu) {
		for (var slot : menu.getMenu().slots) {
			ItemStack stack = slot.getItem();
			if (stack.isEmpty() || slot.container instanceof Inventory) continue;
			String name = Text.plain(stack.getHoverName()).strip();
			if (!name.equalsIgnoreCase("Accessory Bag") && !name.equalsIgnoreCase("Thaumaturgy")) continue;
			Seen now = read(ItemData.lore(stack), seen);
			if (now.equals(seen)) continue;
			seen = now;
			save();
		}
	}

	static Seen read(List<String> lore, Seen before) {
		int power = 0, have = 0, all = 0;
		String times = "";
		for (String raw : lore) {
			String line = raw.replaceAll("§.", "");
			var m = POWER.matcher(line);
			if (m.find()) power = number(m.group(1));
			m = HAVE.matcher(line);
			if (m.find()) {
				have = number(m.group(1));
				all = number(m.group(2));
			}
			m = TIMES.matcher(line);
			if (m.find()) times = m.group(1);
		}
		if (power <= 0) return before;
		// The menu only says the power. What the NPC said still holds while that hasn't changed.
		if (all == 0 && power == before.power) return before;
		return new Seen(power, have, all, times);
	}

	private static int number(String s) {
		try {
			return Integer.parseInt(s.replace(",", ""));
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	private void save() {
		if (file == null) return;
		Path to = file;
		String json = new Gson().toJson(seen);
		DISK.execute(() -> {
			try {
				Files.createDirectories(to.getParent());
				Path part = to.resolveSibling(to.getFileName() + ".tmp");
				Files.writeString(part, json);
				Files.move(part, to, StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException e) {
				Zenith.LOG.warn("Couldn't save your magical power", e);
			}
		});
	}
}
