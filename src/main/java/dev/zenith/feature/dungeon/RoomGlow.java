package dev.zenith.feature.dungeon;

import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.Entities;
import dev.zenith.core.Feature;
import dev.zenith.setting.BoolSetting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;

/**
 * Room Glow: in a dungeon, only the mobs in the room you're in glow, and with "Starred mobs only" just the starred
 * ones (✯ in their name tag), the ones the room needs killed. The server lights mobs up through walls from every room
 * around; this keeps the glow to what you're clearing. A room is told by the map's own squares, so one that bends
 * round another (an L) doesn't take in the room in its crook. Players are left as they are.
 */
public final class RoomGlow extends Feature {
	private static RoomGlow instance;

	private final BoolSetting starredOnly = add(new BoolSetting("starred", "Starred mobs only", "Only the starred mobs (✯ in their name) glow: the ones the room needs killed for its secrets and score.", true));

	/** The room you're in, by one of its map squares ({column, row}); null when it can't be told. */
	private volatile int[] room;
	/** Mobs whose name tag carries the star, by entity id, read every few ticks. */
	private volatile Set<Integer> starred = Set.of();
	private int ticks;

	public RoomGlow() {
		super("roomGlow", "Room Glow", "Only mobs in the room you're in glow, so you're not distracted by mobs through the walls in other rooms.", Category.DUNGEONS, true);
		instance = this;
	}

	@Override
	public void init() {
		Dungeon.init();
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (!enabled() || !Area.inDungeon() || !Dungeon.placed() || mc.level == null) {
				room = null;
				return;
			}
			if (++ticks % 5 != 0) return;
			DungeonLayout.Room here = Dungeon.roomHere();
			room = here == null ? null : here.cells().getFirst();
			Set<Integer> stars = new HashSet<>();
			for (Entity e : mc.level.entitiesForRendering()) {
				if (!Entities.name(e).contains("✯")) continue;
				Entity mob = Entities.owner(e, m -> m instanceof LivingEntity && !(m instanceof ArmorStand) && !(m instanceof Player));
				if (mob != null) stars.add(mob.getId());
			}
			starred = stars;
		});
	}

	/** Whether a thing should glow, by this feature's say: true or false for a mob in a dungeon whose room is known, null to leave it to the game. */
	public static Boolean glows(Entity e) {
		RoomGlow g = instance;
		int[] here = g == null ? null : g.room;
		if (here == null || !(e instanceof LivingEntity) || e instanceof Player || !Dungeon.placed()) return null;
		Vec3 at = e.position();
		DungeonLayout.Room in = Dungeon.layout().roomAt(Dungeon.fit().mapX(at.x), Dungeon.fit().mapY(at.z));
		boolean inside = false;
		if (in != null) for (int[] c : in.cells()) inside |= c[0] == here[0] && c[1] == here[1];
		// A stand is never made to glow (most only hold a name tag), but one in another room doesn't keep the server's glow.
		if (e instanceof ArmorStand) return inside ? null : Boolean.FALSE;
		if (inside && g.starredOnly.on()) return g.starred.contains(e.getId());
		return inside;
	}
}
