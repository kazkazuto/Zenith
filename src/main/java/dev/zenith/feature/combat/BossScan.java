package dev.zenith.feature.combat;

import com.google.gson.GsonBuilder;
import dev.zenith.Zenith;
import dev.zenith.core.Entities;
import dev.zenith.core.Text;
import dev.zenith.mixin.BossBarAccess;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Writes down what a boss shows during a fight, to build its health panel from: the text over entities near you, their
 * types, and the boss bars. Each different text once, numbers aside, into config/zenith/boss-scan.json.
 */
public final class BossScan {
	private static final Map<String, String> SEEN = new LinkedHashMap<>();
	private static boolean active, hooked;
	private static int ticks;

	private BossScan() {
	}

	public static void toggle() {
		if (active) {
			active = false;
			save();
			tell("Boss scan stopped: " + SEEN.size() + " lines saved to config/zenith/boss-scan.json");
			return;
		}
		if (!hooked) {
			hooked = true;
			ClientTickEvents.END_CLIENT_TICK.register(BossScan::tick);
		}
		SEEN.clear();
		active = true;
		tell("Recording boss names and bars. Fight the boss through every phase, then run /z scanboss again.");
	}

	private static void tick(Minecraft mc) {
		if (!active || mc.level == null || mc.player == null || ++ticks % 5 != 0) return;
		int before = SEEN.size();
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e.distanceToSqr(mc.player) > 48 * 48) continue;
			Component text = e instanceof Display.TextDisplay d ? d.getText() : e.getCustomName();
			String shown = text == null ? Entities.name(e) : Text.plain(text);
			if (shown != null && !shown.isBlank()) keep("entity " + e.getType().toShortString(), shown);
		}
		for (var bar : ((BossBarAccess) mc.gui.getBossOverlay()).zenith$events().values()) {
			keep("bossbar " + bar.getColor() + " " + Math.round(bar.getProgress() * 100) + "%", Text.plain(bar.getName()));
		}
		if (SEEN.size() != before) save();
	}

	private static void keep(String what, String text) {
		if (SEEN.size() >= 3_000) return;
		// One of each shape: a health counting down would otherwise fill the file.
		SEEN.putIfAbsent(what.replaceAll("\\d+", "#") + " | " + text.replaceAll("[\\d.,]+", "#"), what + " | " + text);
	}

	private static void save() {
		try {
			Path file = FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("boss-scan.json");
			Files.createDirectories(file.getParent());
			Files.writeString(file, new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(SEEN.values()));
		} catch (Exception e) {
			Zenith.LOG.warn("Couldn't save the boss scan", e);
		}
	}

	private static void tell(String message) {
		Minecraft.getInstance().gui.getChat().addClientSystemMessage(Component.literal("§d[Zenith] §7" + message));
	}
}
