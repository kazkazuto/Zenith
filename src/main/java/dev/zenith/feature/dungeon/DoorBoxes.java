package dev.zenith.feature.dungeon;

import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.World;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ColorSetting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/** Boxes the locked wither and blood doors the dungeon map knows about, through walls. */
public final class DoorBoxes extends Feature {
	private record Door(AABB box, boolean blood) {
	}

	private final BoolSetting line = add(new BoolSetting("tracer", "Line to the nearest", "A line from you to the nearest locked door.", true));
	private final ColorSetting wither = add(new ColorSetting("wither", "Wither door color", "", 0xFFC8C8D0));
	private final ColorSetting blood = add(new ColorSetting("blood", "Blood door color", "", 0xFFFF3030));

	private List<Door> doors = List.of();
	private int ticks;
	/** A boss is talking: you're through to its room, and the doors behind don't matter. */
	private boolean bossRoom;
	private Object level;

	public DoorBoxes() {
		super("doorBoxes", "Locked Door Boxes", "Shows locked wither and blood doors through walls.", Category.DUNGEONS, true);
	}

	@Override
	public void init() {
		Dungeon.init();
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
		World.paint(this::paint);
		dev.zenith.core.Chat.listen(l -> {
			String said = l.text().strip();
			if (said.startsWith("[BOSS] ") && !said.startsWith("[BOSS] The Watcher") && Area.inDungeon()) bossRoom = true;
		});
	}

	private void tick(Minecraft mc) {
		if (mc.level != level) {
			level = mc.level;
			bossRoom = false;
		}
		if (++ticks % 10 != 0) return;
		if (bossRoom || !enabled() || mc.level == null || mc.player == null || !Area.inDungeon() || !Dungeon.placed()) {
			doors = List.of();
			return;
		}
		DungeonLayout layout = Dungeon.layout();
		MapFit fit = Dungeon.fit();
		List<Door> out = new ArrayList<>();
		for (DungeonLayout.Door d : layout.doors) {
			if (d.lock() != DungeonLayout.Lock.WITHER && d.lock() != DungeonLayout.Lock.BLOOD) continue;
			boolean red = d.lock() == DungeonLayout.Lock.BLOOD;
			int[] at = fit.door(layout, d);
			AABB box = Dungeon.doorBox(mc.level, new BlockPos(at[0], 70, at[1]), red ? Blocks.RED_TERRACOTTA : Blocks.COAL_BLOCK);
			// Too far to see its blocks yet: a door-sized box where the map puts it.
			if (box == null) box = new AABB(at[0] - 1, 69, at[1] - 1, at[0] + 2, 73, at[1] + 2);
			out.add(new Door(box, red));
		}
		doors = out;
	}

	private void paint() {
		if (!enabled() || doors.isEmpty()) return;
		var player = Minecraft.getInstance().player;
		Door nearest = null;
		for (Door d : doors) {
			World.box(d.box.inflate(.02), (d.blood ? blood : wither).argb() | 0xFF000000, true, true, true);
			if (nearest == null || d.box.getCenter().distanceToSqr(player.position()) < nearest.box.getCenter().distanceToSqr(player.position())) nearest = d;
		}
		if (line.on() && nearest != null) World.tracer(nearest.box.getCenter(), (nearest.blood ? blood : wither).argb() | 0xFF000000);
	}
}
