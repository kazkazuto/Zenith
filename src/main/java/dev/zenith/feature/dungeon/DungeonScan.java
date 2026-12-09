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
	 * How a cell joins the next, read along the whole line between them at walking height: a spot is open when it
	 * has a floor with two blocks of room above it. Open along most of the line, it's one room carried on; open in a
	 * short stretch, a door; never open, a wall (or nothing at all).
	 */
	private static Link link(ClientLevel level, DungeonLayout l, MapFit fit, int gx, int gy, boolean east, int roof) {
		int open = 0, run = 0, best = 0, total = 0;
		for (int k = 2; k < l.roomSize - 2; k++) {
			double px, py;
			if (east) {
				px = l.originX + gx * l.pitch + l.roomSize + (l.pitch - l.roomSize) / 2.0;
				py = l.originY + gy * l.pitch + k + 0.5;
			} else {
				px = l.originX + gx * l.pitch + k + 0.5;
				py = l.originY + gy * l.pitch + l.roomSize + (l.pitch - l.roomSize) / 2.0;
			}
			// One map pixel is about a block, but a cell is 31 blocks: step through every block of the line.
			double wx0 = fit.worldX(px), wz0 = fit.worldZ(py);
			int x = Mth.floor(wx0), z = Mth.floor(wz0);
			total++;
			if (walkable(level, x, z, roof)) {
				open++;
				run++;
				best = Math.max(best, run);
			} else run = 0;
		}
		// The line in map pixels is a cell long; scaled up it covers the cell's 31 blocks a pixel at a time.
		if (total == 0 || best == 0) return Link.NONE;
		return open >= total * 0.55f ? Link.ROOM : Link.DOOR;
	}

	/** Whether a column has somewhere to stand below the roof: a solid block with two free blocks above it. */
	private static boolean walkable(ClientLevel level, int x, int z, int roof) {
		if (!level.hasChunk(x >> 4, z >> 4)) return false;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, 0, z);
		boolean free1 = false, free2 = false;
		for (int y = roof - 1; y > Math.max(level.getMinY(), roof - 60); y--) {
			p.setY(y);
			BlockState s = level.getBlockState(p);
			boolean free = s.isAir() || !s.blocksMotion();
			if (!free && free1 && free2) return true;
			free2 = free1;
			free1 = free;
		}
		return false;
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
