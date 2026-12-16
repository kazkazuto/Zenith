package dev.zenith.feature.dungeon.puzzle;

import dev.zenith.core.World;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The board is nine blocks in a square, a button on each empty one and a map in a frame on each taken one. The machine
 * plays X and goes first. Every turn of yours the best move is marked, with how the rest goes if both play well.
 */
final class TicTacToeSolver {
	/** Which way a board faces, and the steps along a row and down to the next. */
	private record Plane(int nx, int ny, int nz, int cx, int cy, int cz, int rx, int ry, int rz) {
		static final Plane FLOOR = new Plane(0, 1, 0, 1, 0, 0, 0, 0, 1);

		static Plane of(BlockState s) {
			if (!(s.getBlock() instanceof ButtonBlock)) return null;
			AttachFace face = s.getValue(BlockStateProperties.ATTACH_FACE);
			if (face == AttachFace.FLOOR) return FLOOR;
			if (face != AttachFace.WALL) return null;
			return switch (s.getValue(BlockStateProperties.HORIZONTAL_FACING)) {
				case NORTH -> new Plane(0, 0, -1, -1, 0, 0, 0, -1, 0);
				case SOUTH -> new Plane(0, 0, 1, 1, 0, 0, 0, -1, 0);
				case EAST -> new Plane(1, 0, 0, 0, 0, -1, 0, -1, 0);
				case WEST -> new Plane(-1, 0, 0, 0, 0, 1, 0, -1, 0);
				default -> null;
			};
		}
	}

	private record Grid(BlockPos corner, Plane plane) {
		BlockPos support(int i) {
			return corner.offset(plane.cx * (i % 3) + plane.rx * (i / 3), plane.cy * (i % 3) + plane.ry * (i / 3), plane.cz * (i % 3) + plane.rz * (i / 3));
		}

		BlockPos button(int i) {
			return support(i).offset(plane.nx, plane.ny, plane.nz);
		}
	}

	private static final int[][] LINES = {{0, 1, 2}, {3, 4, 5}, {6, 7, 8}, {0, 3, 6}, {1, 4, 7}, {2, 5, 8}, {0, 4, 8}, {2, 4, 6}};
	/** Centre, corners, then edges: the order equal moves are preferred in. */
	private static final int[] ORDER = {4, 0, 2, 6, 8, 1, 3, 5, 7};

	private Grid grid;
	private int[] last, stable;
	private int same, ticks;
	private final List<Integer> plan = new ArrayList<>();

	void reset() {
		grid = null;
		last = stable = null;
		plan.clear();
	}

	void tick(Minecraft mc) {
		ticks++;
		if (grid == null) {
			if (ticks % 20 != 0 || (grid = find(mc)) == null) return;
		}
		if (ticks % 4 != 0) return;
		int[] now = read(mc, grid);
		if (now == null) {
			if (mc.player.position().distanceTo(Vec3.atCenterOf(grid.support(4))) > 24) reset();
			return;
		}
		same = Arrays.equals(now, last) ? same + 1 : 0;
		last = now;
		// A frame can arrive before its picture: only a board that holds still is believed.
		if (same >= 2 && !Arrays.equals(now, stable)) {
			stable = now.clone();
			plan.clear();
			plan.addAll(line(now));
		}
	}

	private static Grid find(Minecraft mc) {
		Set<Grid> found = new HashSet<>();
		BlockPos at = mc.player.blockPosition();
		for (BlockPos pos : BlockPos.betweenClosed(at.offset(-12, -8, -12), at.offset(12, 8, 12))) {
			Plane plane = Plane.of(mc.level.getBlockState(pos));
			if (plane == null) continue;
			BlockPos support = pos.offset(-plane.nx, -plane.ny, -plane.nz).immutable();
			for (int i = 0; i < 9; i++) {
				Grid g = new Grid(support.offset(-plane.cx * (i % 3) - plane.rx * (i / 3), -plane.cy * (i % 3) - plane.ry * (i / 3),
						-plane.cz * (i % 3) - plane.rz * (i / 3)), plane);
				if (found.contains(g)) continue;
				int[] cells = read(mc, g);
				// A bare square of buttons could be anything: a board has at least the machine's first mark.
				if (cells != null && Arrays.stream(cells).anyMatch(c -> c != 0)) found.add(g);
			}
		}
		return found.size() == 1 ? found.iterator().next() : null;
	}

	/** Each cell: 0 empty, 1 X, 2 O; null when any can't be read. */
	private static int[] read(Minecraft mc, Grid g) {
		int[] out = new int[9];
		for (int i = 0; i < 9; i++) {
			BlockPos support = g.support(i), button = g.button(i);
			if (!mc.level.hasChunkAt(support) || mc.level.getBlockState(support).isAir()) return null;
			Vec3 face = Vec3.atCenterOf(support).add(g.plane.nx * 0.5, g.plane.ny * 0.5, g.plane.nz * 0.5);
			List<ItemFrame> frames = mc.level.getEntitiesOfClass(ItemFrame.class, new AABB(face, face).inflate(0.4));
			if (!frames.isEmpty()) {
				MapItemSavedData map = net.minecraft.world.item.MapItem.getSavedData(frames.getFirst().getItem(), mc.level);
				if (map == null || (out[i] = mark(map.colors)) < 0) return null;
				continue;
			}
			BlockState s = mc.level.getBlockState(button);
			if (!g.plane.equals(Plane.of(s)) || s.getValue(BlockStateProperties.POWERED)) return null;
		}
		return out;
	}

	/** A red drawing: filled in the middle is an X, hollow is an O. -1 while there's no drawing. */
	private static int mark(byte[] colors) {
		if (colors == null || colors.length != 16384) return -1;
		boolean any = false;
		for (int y = 0; y < 128 && !any; y += 8) {
			for (int x = 0; x < 128; x += 8) {
				if (ink(colors[x + y * 128])) {
					any = true;
					break;
				}
			}
		}
		if (!any) return -1;
		int middle = 0;
		for (int y = -2; y <= 2; y++) {
			for (int x = -2; x <= 2; x++) if (ink(colors[64 + x + (64 + y) * 128])) middle++;
		}
		return middle >= 5 ? 1 : 2;
	}

	private static boolean ink(byte packed) {
		int c = MapColor.getColorFromPackedId(packed & 255);
		int r = c >> 16 & 255, gr = c >> 8 & 255, b = c & 255;
		return c >>> 24 != 0 && r > 90 && r > gr + 40 && r > b + 40;
	}

	/** The moves from here with both sides playing their best, yours first; empty when it isn't your turn. */
	static List<Integer> line(int[] board) {
		List<Integer> out = new ArrayList<>();
		int x = 0, o = 0;
		for (int c : board) {
			if (c == 1) x++;
			else if (c == 2) o++;
		}
		if (x != o + 1) return out;
		int[] b = board.clone();
		int turn = 2;
		while (winner(b) == 0) {
			int best = -1, score = Integer.MIN_VALUE;
			for (int m : ORDER) {
				if (b[m] != 0) continue;
				b[m] = turn;
				int s = -score(b, 3 - turn);
				b[m] = 0;
				if (s > score) {
					score = s;
					best = m;
				}
			}
			if (best < 0) break;
			out.add(best);
			b[best] = turn;
			turn = 3 - turn;
		}
		return out;
	}

	/** How good the board is for the side about to move: a sooner win counts for more. */
	private static int score(int[] b, int turn) {
		int left = 0;
		for (int c : b) if (c == 0) left++;
		if (winner(b) != 0) return -(left + 1);
		if (left == 0) return 0;
		int best = Integer.MIN_VALUE;
		for (int m = 0; m < 9; m++) {
			if (b[m] != 0) continue;
			b[m] = turn;
			best = Math.max(best, -score(b, 3 - turn));
			b[m] = 0;
		}
		return best;
	}

	private static int winner(int[] b) {
		for (int[] l : LINES) if (b[l[0]] != 0 && b[l[0]] == b[l[1]] && b[l[0]] == b[l[2]]) return b[l[0]];
		return 0;
	}

	void paint() {
		if (grid == null) return;
		// 1 is your move now; 2, 3 and on are how it goes if the machine plays its best.
		for (int k = 0; k < plan.size(); k++) {
			BlockPos at = grid.button(plan.get(k));
			boolean mine = k % 2 == 0;
			if (k == 0) World.box(new AABB(at).deflate(0.08), 0xFF5CE65C, true, true, true);
			else World.box(new AABB(at).deflate(0.3), mine ? 0xA05CE65C : 0xA0FF6B6B, true, false, true);
			World.text(Vec3.atCenterOf(at), Integer.toString(k + 1), mine ? 0xFFFFFFFF : 0xFFFF9D9D);
		}
	}
}
