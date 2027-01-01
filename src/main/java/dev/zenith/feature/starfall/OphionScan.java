package dev.zenith.feature.starfall;

import dev.zenith.Zenith;
import dev.zenith.core.Chat;
import dev.zenith.core.Entities;
import dev.zenith.core.Owner;
import dev.zenith.core.Text;
import dev.zenith.mixin.BossBarAccess;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Writes down what Ophion is made of and how it moves, to build its tracker from. It starts with Ophion's boss bar and
 * stops a little after the bar is gone. Every entity loaded nearby is kept, named or not, but never other players.
 * One file for each fight goes to config/zenith/ophion-scan. Only for the owner.
 */
public final class OphionScan {
	private static final int MOST_LINES = 250_000;
	private static final int STOP_AFTER = 200;

	private static final class Seen {
		Vec3 at, offset;
		String about;
	}

	private static final Map<Integer, Seen> SEEN = new HashMap<>();
	private static BufferedWriter out;
	private static String bar = "";
	private static int age, without, lines, parts;

	private OphionScan() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(OphionScan::tick);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> stop(false));
		Chat.listen(line -> {
			// The server's own lines, which say when it lands, dives and falls.
			if (out != null && (line.text().startsWith("✦") || line.text().toLowerCase(Locale.ROOT).startsWith("ophion"))) write("chat " + line.text());
		});
	}

	private static String bar(Minecraft mc) {
		for (var event : ((BossBarAccess) mc.gui.getBossOverlay()).zenith$events().values()) {
			String text = Text.plain(event.getName());
			if (text.contains("Ophion, the World Serpent")) return text;
		}
		return null;
	}

	private static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null || !Owner.is()) return;
		String now = bar(mc);
		if (out == null) {
			if (now == null) return;
			start();
			if (out == null) return;
		}
		age++;
		without = now == null ? without + 1 : 0;
		if (without > STOP_AFTER || lines > MOST_LINES) {
			stop(true);
			return;
		}
		if (now != null && age % 20 == 1 && !now.equals(bar)) write("bar " + (bar = now));
		if (age % 5 != 1) return;
		if (age % 20 == 1) write("me " + place(mc.player.position()));

		Set<Integer> here = new HashSet<>();
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e instanceof Player || e instanceof ItemEntity || e instanceof ExperienceOrb) continue;
			here.add(e.getId());
			look(e);
		}
		SEEN.keySet().removeIf(id -> {
			if (here.contains(id)) return false;
			write("gone #" + id);
			return true;
		});
		if (age % 100 == 1) flush();
	}

	private static void look(Entity e) {
		Seen seen = SEEN.get(e.getId());
		Vec3 at = e.position(), offset = offset(e);
		boolean fresh = seen == null;
		if (fresh) {
			SEEN.put(e.getId(), seen = new Seen());
			parts++;
		}
		// Numbers change with every hit, so only a new kind of text or model is written again.
		String about = about(e);
		String shape = about.replaceAll("[\\d.,]+[KMBT]?", "#");
		if (!shape.equals(seen.about)) {
			seen.about = shape;
			write((fresh ? "new #" : "now #") + e.getId() + " " + about);
		}
		if (fresh || at.distanceToSqr(seen.at) > .0625 || offset.distanceToSqr(seen.offset) > .0625) {
			seen.at = at;
			seen.offset = offset;
			write("at #" + e.getId() + " " + place(at) + (offset.equals(Vec3.ZERO) ? "" : " + " + place(offset))
					+ String.format(Locale.ROOT, " turn %.0f %.0f", e.getYRot(), e.getXRot()));
		}
	}

	/** How far from its own spot a display is drawn: a serpent can move by this alone. */
	private static Vec3 offset(Entity e) {
		if (!(e instanceof Display d) || d.renderState() == null) return Vec3.ZERO;
		var move = d.renderState().transformation().get(1).translation();
		return new Vec3(move.x(), move.y(), move.z());
	}

	private static String about(Entity e) {
		StringBuilder s = new StringBuilder(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath());
		String name = Entities.name(e);
		if (!name.isBlank()) s.append(" name=\"").append(name.replace('\n', '|')).append('"');
		if (e instanceof Display.ItemDisplay d) s.append(" shows=").append(item(d.getItemStack()));
		if (e instanceof Display.BlockDisplay d) s.append(" block=").append(BuiltInRegistries.BLOCK.getKey(d.getBlockState().getBlock()));
		if (e instanceof Display d && d.renderState() != null) {
			var scale = d.renderState().transformation().get(1).scale();
			s.append(String.format(Locale.ROOT, " size=%.1f/%.1f/%.1f", scale.x(), scale.y(), scale.z()));
		}
		if (e instanceof LivingEntity living) {
			for (EquipmentSlot slot : EquipmentSlot.values()) {
				ItemStack worn = living.getItemBySlot(slot);
				if (!worn.isEmpty()) s.append(' ').append(slot.getName()).append('=').append(item(worn));
			}
			s.append(String.format(Locale.ROOT, " scale=%.2f", living.getScale()));
		}
		if (e.isInvisible()) s.append(" invisible");
		if (e.isCurrentlyGlowing()) s.append(" glowing");
		if (e.getVehicle() != null) s.append(" on=").append(e.getVehicle().getId());
		return s.toString();
	}

	private static String item(ItemStack stack) {
		String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
		var model = stack.get(DataComponents.ITEM_MODEL);
		if (model != null && !model.toString().equals(id)) id += "/" + model;
		var face = stack.get(DataComponents.PROFILE);
		if (face != null) for (var texture : face.partialProfile().properties().get("textures")) id += "/face:" + Integer.toHexString(texture.value().hashCode());
		return id;
	}

	private static String place(Vec3 v) {
		return String.format(Locale.ROOT, "%.1f %.1f %.1f", v.x, v.y, v.z);
	}

	private static void start() {
		SEEN.clear();
		bar = "";
		age = without = lines = parts = 0;
		try {
			Path folder = FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("ophion-scan");
			Files.createDirectories(folder);
			out = Files.newBufferedWriter(folder.resolve(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss")) + ".txt"));
			tell("Recording Ophion for its tracker. Fight it as usual.");
		} catch (IOException e) {
			Zenith.LOG.warn("Couldn't start the Ophion recording", e);
		}
	}

	private static void stop(boolean say) {
		if (out == null) return;
		try {
			out.close();
			if (say) tell("Ophion recorded: " + parts + " parts and mobs, " + lines + " lines.");
		} catch (IOException e) {
			Zenith.LOG.warn("Couldn't finish the Ophion recording", e);
		}
		out = null;
		SEEN.clear();
	}

	private static void write(String line) {
		if (out == null) return;
		try {
			out.write(age + " " + line.replace('\n', '|'));
			out.newLine();
			lines++;
		} catch (IOException e) {
			Zenith.LOG.warn("The Ophion recording stopped", e);
			stop(false);
		}
	}

	private static void flush() {
		if (out == null) return;
		try {
			out.flush();
		} catch (IOException e) {
			Zenith.LOG.warn("Couldn't save the Ophion recording", e);
		}
	}

	private static void tell(String message) {
		Minecraft.getInstance().gui.getChat().addClientSystemMessage(Component.literal("§d[Zenith] §7" + message));
	}
}
