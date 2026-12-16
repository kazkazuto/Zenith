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
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

/**
 * A waypoint on the wormhole core once you've seen its "WORMHOLE CORE" label on screen with nothing solid in the way. It
 * goes when you're back beside the spot and the core is no longer there, or when you change world.
 */
public final class WormholeWaypoint extends Feature {
	private final BoolSetting alert = add(new BoolSetting("alert", "Alert", "A pill at the top of the screen and a chime when the core is spotted.", true));
	private Vec3 core;
	private Object level;
	private int ticks, gone;

	public WormholeWaypoint() {
		super("wormholeCore", "Wormhole Core Waypoint", "Marks the wormhole core once you've seen it.", Category.MINING, true);
	}

	@Override
	public void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.level != level) {
				level = mc.level;
				core = null;
			}
			if (enabled() && mc.level != null && mc.player != null && ++ticks % 4 == 0) look(mc);
		});
		World.paint(() -> {
			if (enabled() && core != null) Waypoints.mark(Minecraft.getInstance(), core, "Wormhole Core", 0xFFFF55FF);
		});
	}

	private void look(Minecraft mc) {
		boolean there = false;
		for (Entity e : mc.level.entitiesForRendering()) {
			String name = Entities.name(e);
			if (name.isEmpty()) continue;
			String n = name.toLowerCase(Locale.ROOT);
			if (!n.contains("wormhole core") && !n.contains("one hit shatters it")) continue;
			// The label floats over the core.
			Vec3 at = e.position().add(0, -2, 0);
			if (core != null && core.distanceTo(at) < 6) {
				there = true;
				continue;
			}
			if (!Sighting.sees(e.position(), 64) && !Sighting.sees(at, 64)) continue;
			core = at;
			there = true;
			if (alert.on()) {
				Toasts.show("§d✦ §fWormhole Core found", 0xFFFF55FF);
				mc.player.playSound(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_CHIME.value(), 1f, 1.4f);
			}
		}
		// Standing by it with no label for a couple of seconds: it's been shattered.
		if (core == null || there || mc.player.position().distanceTo(core) > 16) gone = 0;
		else if (++gone > 10) core = null;
	}
}
