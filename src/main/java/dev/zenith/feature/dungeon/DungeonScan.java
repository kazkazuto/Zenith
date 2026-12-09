package dev.zenith.feature.dungeon;

import dev.zenith.core.Area;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads the dungeon straight from the world (staff only): every grid cell with a room built in it, and how each joins
 * the next (the same room carried on, a door, or nothing), as soon as the server has sent those chunks. The map then
 * shows every room before anyone has been in it. Also gives each room's "core", a fingerprint of the blocks down the
 * middle of a cell, so a room is known again in a later run whichever way it's turned.
 */
public final class DungeonScan {
	public enum Link {NONE, DOOR, ROOM}

	/** One grid cell with a room in it, and what joins it to the cells east and south. */
	public record Cell(int gx, int gy, int top, Link east, Link south) {
	}

	private static List<Cell> cells = List.of();
	private static boolean ready;
	private static int ticks;

	private DungeonScan() {
	}

	static void init() {
		if (ready) return;
		ready = true;
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.level == null || !Area.inDungeon() || DungeonMap.INSTANCE == null || !DungeonMap.INSTANCE.scanning()) {
				cells = List.of();
				return;
			}
			if (++ticks % 10 == 0) scan(mc.level);
		});
	}

	public static List<Cell> cells() {
		return cells;
	}

	/** The grid, as many cells as fit on the map from the layout's origin. */
	private static void scan(ClientLevel level) {
		DungeonLayout l = Dungeon.layout();
		MapFit fit = Dungeon.fit();
		if (l == null || !fit.ready()) return;
		int n = Math.min(6, (DungeonLayout.SIZE - l.originX) / l.pitch + 1), m = Math.min(6, (DungeonLayout.SIZE - l.originY) / l.pitch + 1);
		int[][] tops = new int[n][m];
		for (int gx = 0; gx < n; gx++)
			for (int gy = 0; gy < m; gy++) {
				double px = l.originX + gx * l.pitch + l.roomSize / 2.0, py = l.originY + gy * l.pitch + l.roomSize / 2.0;
				tops[gx][gy] = top(level, Mth.floor(fit.worldX(px)), Mth.floor(fit.worldZ(py)));
			}
		List<Cell> out = new ArrayList<>();
		for (int gx = 0; gx < n; gx++)
			for (int gy = 0; gy < m; gy++) {
				if (tops[gx][gy] == NONE) continue;
				Link east = gx + 1 < n && tops[gx + 1][gy] != NONE ? link(level, l, fit, gx, gy, true, tops[gx][gy]) : Link.NONE;
				Link south = gy + 1 < m && tops[gx][gy + 1] != NONE ? link(level, l, fit, gx, gy, false, tops[gx][gy]) : Link.NONE;
				out.add(new Cell(gx, gy, tops[gx][gy], east, south));
			}
		cells = out;
	}

	private static final int NONE = Integer.MIN_VALUE;

	/** The highest block in a column, or NONE when the column is empty or its chunk isn't loaded yet. */
	static int top(ClientLevel level, int x, int z) {
		if (!level.hasChunk(x >> 4, z >> 4)) return NONE;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, 0, z);
		for (int y = Math.min(level.getMaxY(), 200); y > level.getMinY(); y--) {
			p.setY(y);
			if (!level.getBlockState(p).isAir()) return y;
		}
		return NONE;
	}

	/**
	 * The gap between a cell and the next: built up to the roof, the room carries on; built only partway, it's a
	 * door; empty, the rooms aren't joined.
	 */
	private static Link link(ClientLevel level, DungeonLayout l, MapFit fit, int gx, int gy, boolean east, int roof) {
		double gapPx, gapPy;
		if (east) {
			gapPx = l.originX + gx * l.pitch + l.roomSize + (l.pitch - l.roomSize) / 2.0;
			gapPy = l.originY + gy * l.pitch + l.roomSize / 2.0;
		} else {
			gapPx = l.originX + gx * l.pitch + l.roomSize / 2.0;
			gapPy = l.originY + gy * l.pitch + l.roomSize + (l.pitch - l.roomSize) / 2.0;
		}
		int top = top(level, Mth.floor(fit.worldX(gapPx)), Mth.floor(fit.worldZ(gapPy)));
		if (top == NONE) return Link.NONE;
		return top >= roof - 3 ? Link.ROOM : Link.DOOR;
	}

	/** A fingerprint of a column of blocks: which blocks, top to bottom. Air is skipped. */
	static int core(ClientLevel level, int x, int z) {
		if (!level.hasChunk(x >> 4, z >> 4)) return 0;
		int h = 1;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, 0, z);
		for (int y = Math.min(level.getMaxY(), 200); y > level.getMinY(); y--) {
			p.setY(y);
			BlockState s = level.getBlockState(p);
			if (s.isAir()) continue;
			h = h * 31 + BuiltInRegistries.BLOCK.getKey(s.getBlock()).hashCode() + y * 7;
		}
		return h;
	}
}
