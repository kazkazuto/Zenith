package dev.zenith.feature.mining;

import dev.zenith.core.Category;
import dev.zenith.core.Entities;
import dev.zenith.core.Feature;
import dev.zenith.core.World;
import dev.zenith.feature.Waypoints;
import dev.zenith.setting.BoolSetting;
import dev.zenith.ui.Toasts;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A waypoint on each corpse you've actually seen. A corpse is found by its "RIGHT-CLICK to search" tag, and only once
 * it has been on your screen with nothing solid in the way. The waypoint goes when the corpse reads "(searched)".
 */
public final class CorpseWaypoints extends Feature {
	private record Corpse(String name, Vec3 at) {
	}

	private final BoolSetting alert = add(new BoolSetting("alert", "Alert", "A pill at the top of the screen when a corpse is spotted.", true));
	private final List<Corpse> found = new ArrayList<>();
	private final List<Vec3> searched = new ArrayList<>();
	private Object level;
	private int ticks;

	public CorpseWaypoints() {
		super("corpseWaypoints", "Corpse Waypoints", "Marks corpses once you've seen them, until they're searched.", Category.MINING, true);
	}

	@Override
	public void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.level != level) {
				level = mc.level;
				found.clear();
				searched.clear();
			}
			if (enabled() && mc.level != null && mc.player != null && ++ticks % 4 == 0) look(mc);
		});
		World.paint(() -> {
			if (!enabled()) return;
			for (Corpse c : found) Waypoints.mark(Minecraft.getInstance(), c.at, c.name, 0xFF6BFF9A);
		});
	}

	private void look(Minecraft mc) {
		List<Entity> tags = new ArrayList<>();
		List<Entity> waiting = new ArrayList<>();
		for (Entity e : mc.level.entitiesForRendering()) {
			String name = Entities.name(e);
			if (name.isEmpty()) continue;
			String n = name.toLowerCase(Locale.ROOT);
			if (n.contains("(searched)")) {
				Vec3 at = e.position();
				if (searched.stream().noneMatch(s -> near(s, at))) searched.add(at);
			} else if (n.contains("right-click") && n.contains("search")) waiting.add(e);
			if (n.contains("☠")) tags.add(e);
		}
		found.removeIf(c -> searched.stream().anyMatch(s -> near(s, c.at)));
		for (Entity e : waiting) {
			Vec3 at = body(mc, e);
			if (searched.stream().anyMatch(s -> near(s, at)) || found.stream().anyMatch(c -> near(c.at, at))) continue;
			if (!Sighting.sees(e.position(), 48) && !Sighting.sees(at.add(0, 0.8, 0), 48)) continue;
			// Its name is on the line with the skull: in the same tag, or one just above.
			String name = "Corpse";
			for (Entity t : tags) {
				if (!near(t.position(), e.position())) continue;
				String line = Entities.name(t).lines().filter(l -> l.contains("☠")).findFirst().orElse("");
				String clean = line.replace("☠", "").trim();
				if (!clean.isEmpty()) name = clean;
			}
			found.add(new Corpse(name, at));
			if (alert.on()) Toasts.show("§a☠ §fCorpse spotted§7: " + name, 0xFF6BFF9A);
		}
	}

	/** The corpse itself: the armor stand under its tag, or just below the tag when there's none. */
	private static Vec3 body(Minecraft mc, Entity tag) {
		Vec3 t = tag.position();
		ArmorStand best = null;
		double bestD = 9;
		for (ArmorStand a : mc.level.getEntitiesOfClass(ArmorStand.class, new AABB(t, t).inflate(1.5, 3, 1.5))) {
			if (!Entities.name(a).isEmpty()) continue;
			double d = a.position().distanceToSqr(t);
			if (d < bestD) {
				bestD = d;
				best = a;
			}
		}
		return best != null ? best.position() : t.add(0, -1.6, 0);
	}

	/** Two tags or spots belonging to one corpse: within a couple of blocks across, a few up and down. */
	private static boolean near(Vec3 a, Vec3 b) {
		double dx = a.x - b.x, dz = a.z - b.z;
		return dx * dx + dz * dz < 4 && Math.abs(a.y - b.y) < 4;
	}
}
