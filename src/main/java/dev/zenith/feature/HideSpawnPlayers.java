package dev.zenith.feature;

import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.Text;
import dev.zenith.setting.IntSetting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Cull the spawn crowd before render-state extraction. Never remove entities from the world. */
public final class HideSpawnPlayers extends Feature {
	private static HideSpawnPlayers instance;
	private final IntSetting radius = add(new IntSetting("radius", "Spawn radius",
			"Distance from the center of Hub spawn in blocks.", 32, 8, 64, " blocks"));
	private final Set<Entity> hidden = Collections.newSetFromMap(new IdentityHashMap<>());
	private final Map<String, Player> crowd = new HashMap<>();

	public HideSpawnPlayers() {
		super("hideSpawnPlayers", "Hide Players at Spawn",
				"Improve FPS in the Hub village by hiding other players and their name tags around spawn.",
				Category.VISUAL, false);
		instance = this;
	}

	@Override public void init() {
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
	}

	static boolean hub(Identifier level, Area.Place place) {
		// The Advent Calendar can take over the sidebar.
		if (level.getNamespace().equals("dragsim")) return level.getPath().equals("hub") || level.getPath().equals("village");
		return place == Area.Place.HUB;
	}

	static boolean inside(double x, double y, double z, int radius) {
		double dx = x - .5, dz = z - .5;
		return Math.abs(y - 101) <= 20 && dx * dx + dz * dz <= radius * radius;
	}

	private void tick(Minecraft mc) {
		if (!enabled() || mc.player == null || mc.level == null || mc.getConnection() == null
				|| !hub(mc.level.dimension().identifier(), Area.place())) {
			if (!hidden.isEmpty()) hidden.clear();
			return;
		}
		if (mc.player.tickCount % 4 != 0) return;
		int range = radius.get();
		hidden.clear();
		for (Player p : mc.level.players()) {
			if (p == mc.player || !inside(p.getX(), p.getY(), p.getZ(), range)
					|| mc.getConnection().getPlayerInfo(p.getUUID()) == null) continue;
			hidden.add(p);
			crowd.put(p.getGameProfile().name().toLowerCase(Locale.ROOT), p);
		}
		if (crowd.isEmpty()) return;
		// DragSim can send a separate floating label instead of a vanilla name tag.
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e instanceof Player || !inside(e.getX(), e.getY(), e.getZ(), range + 2)) continue;
			var text = Badges.tagText(e);
			if (text != null && Badges.wearer(e, Text.plain(text), crowd) != null) hidden.add(e);
		}
		crowd.clear();
	}

	public static boolean hidden(Entity entity) {
		return instance != null && instance.enabled() && instance.hidden.contains(entity);
	}
}
