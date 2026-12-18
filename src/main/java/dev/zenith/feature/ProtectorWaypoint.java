package dev.zenith.feature;

import dev.zenith.core.Category;
import dev.zenith.core.Entities;
import dev.zenith.core.Feature;
import dev.zenith.core.Text;
import dev.zenith.core.World;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.phys.Vec3;

/** A beam and the distance on the Endstone Protector once it's loaded, until it's defeated. */
public final class ProtectorWaypoint extends Feature {
	private Object level;
	private Vec3 golem;

	public ProtectorWaypoint() {
		super("protectorWaypoint", "Protector Waypoint", "A beam and the distance on the Endstone Protector while it's up, seen through walls.", Category.TRACKERS, true);
	}

	@Override
	public void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.level != level) {
				level = mc.level;
				golem = null;
			}
			if (mc.player == null || mc.level == null || mc.player.tickCount % 10 != 0) return;
			if (!enabled()) {
				golem = null;
				return;
			}
			// The server's list says when it isn't up any more.
			ProtectorStatus.Status status = ProtectorStatus.read(mc);
			if (status != null && !status.stage().equals("Spawned!")) golem = null;
			for (Entity e : mc.level.entitiesForRendering()) {
				String raw = Entities.name(e).toLowerCase(java.util.Locale.ROOT);
				String name = raw.contains("rotcetorp enotsdne") ? new StringBuilder(raw).reverse().toString() : raw;
				// Not someone's pet, which carries a level or its owner's name.
				if (!name.contains("endstone protector") || name.contains("[lvl") || name.contains("'s endstone")) continue;
				Entity body = Entities.owner(e, x -> x instanceof IronGolem);
				if (body != null && body.isAlive()) golem = body.position();
				else if (!(e instanceof net.minecraft.world.entity.LivingEntity)) golem = e.position();
			}
		});
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
			if (!overlay && ProtectorStatus.defeatedLine(Text.plain(message).trim())) golem = null;
			return true;
		});
		World.paint(() -> {
			Minecraft mc = Minecraft.getInstance();
			if (enabled() && golem != null && mc.player != null) Waypoints.mark(mc, golem, "Endstone Protector", 0xFFFFC94D);
		});
	}
}
