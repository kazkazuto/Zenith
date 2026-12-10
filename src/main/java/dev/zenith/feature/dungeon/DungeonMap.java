package dev.zenith.feature.dungeon;

import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.Staff;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.IntSetting;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Hud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

import java.util.List;

/**
 * The dungeon map on your HUD, drawn clean from the run's map: rooms in their colors, doors, ticks and crosses, puzzle
 * names, and everyone's head. Your own marker follows where you really are, every frame (no waiting on the map to
 * update), and teammates in sight move smoothly too. Staff can also have the whole dungeon scanned from the world the
 * moment it loads, so every room shows before anyone walks in.
 */
public final class DungeonMap extends Feature {
	private final BoolSetting clean = add(new BoolSetting("clean", "Clean rooms", "Draws the rooms as neat colored squares. Off: shows the map exactly as the server draws it.", true));
	private final BoolSetting heads = add(new BoolSetting("heads", "Player heads", "Shows each player as their head, turned the way they're facing.", true));
	private final BoolSetting names = add(new BoolSetting("names", "Puzzle names", "Writes each puzzle's name on its room once it's known.", true));
	private final BoolSetting marks = add(new BoolSetting("marks", "Room ticks", "A tick on cleared rooms, a cross on failed ones and a ? on rooms nobody has seen into.", true));
	private final IntSetting opacity = add(new IntSetting("opacity", "Background", "How dark the map's backing is.", 70, 0, 100, "%"));
	private final BoolSetting scan = add(new BoolSetting("scan", "Scan the whole dungeon", "Reads the dungeon from the world as it loads, so every room and door shows on the map at once, before anyone has been there.", true)).staffOnly();
	private final BoolSetting allNames = add(new BoolSetting("allNames", "Every room's name", "With the scan, writes every room's name on the map, not just puzzles and special rooms.", false)).staffOnly();
	private final BoolSetting funny = add(new BoolSetting("funny", "Funny Map edits", "Your own block edits in dungeon rooms, on your screen only, kept for that room in every run however it's turned. Use edit mode to change them.", false)).staffOnly();
	private final dev.zenith.setting.ActionSetting editMode = add(new dev.zenith.setting.ActionSetting("edit", "Edit mode", "Right-click places the chosen block, left-click removes one, middle-click picks the block you look at. Also /z fmap edit, and /z fmap off to stop.", "Toggle", FunnyMap::toggleEdit)).staffOnly();
	private final dev.zenith.setting.ActionSetting blocks = add(new dev.zenith.setting.ActionSetting("blocks", "Block picker", "Search every block in the game and choose the one edit mode places. Also /z fmap blocks.", "Open", FunnyMap::openPicker)).staffOnly();

	public static DungeonMap INSTANCE;
	private static final Identifier RAW = Identifier.fromNamespaceAndPath(dev.zenith.Zenith.ID, "dungeon_map");
	private DynamicTexture raw;
	private int rawHash;

	public DungeonMap() {
		super("dungeonmap", "Dungeon Map", "The dungeon map on your HUD: clean rooms, doors, ticks, puzzle names and everyone's head, with your own marker moving the moment you do.", Category.DUNGEONS, true);
		INSTANCE = this;
	}

	@Override
	public void init() {
		Dungeon.init();
		DungeonScan.init();
		FunnyMap.init();
		Hud.register(new Widget());
	}

	/** Whether Funny Map edits show: staff only. */
	public boolean funny() {
		return enabled() && funny.on();
	}

	/** Whether the world scan runs: staff only. */
	public boolean scanning() {
		return enabled() && scan.on() && Staff.is();
	}

	private static final int SIZE = 128, PAD = 4;

	private final class Widget implements Hud.Element {
		public String id() {
			return "dungeonmap";
		}

		public String name() {
			return "Dungeon map";
		}

		public float defaultX() {
			return 0.005f;
		}

		public float defaultY() {
			return 0.25f;
		}

		public int[] size(boolean sample) {
			if (sample) return new int[]{SIZE + PAD * 2, SIZE + PAD * 2};
			Minecraft mc = Minecraft.getInstance();
			if (!enabled() || mc.options.hideGui || !Area.inDungeon() || Dungeon.data(mc) == null) return null;
			return new int[]{SIZE + PAD * 2, SIZE + PAD * 2};
		}

		public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
			Minecraft mc = Minecraft.getInstance();
			Draw.round(g, x, y, SIZE + PAD * 2, SIZE + PAD * 2, 6, (Math.round(opacity.get() * 2.55f) << 24) | 0x0C0C12);
			int mx = x + PAD, my = y + PAD;
			MapItemSavedData data = sample ? null : Dungeon.data(mc);
			DungeonLayout layout = Dungeon.layout();
			if (sample || data == null) {
				Draw.textCentered(g, mc.font, "Dungeon map", x + PAD + SIZE / 2, y + PAD + SIZE / 2 - 4, 0xFF9A9AA6);
				return;
			}
			if (clean.on() && layout != null) drawClean(g, mx, my, layout);
			else drawRaw(g, mx, my, data);
			drawPlayers(g, mc, mx, my, data, layout);
		}
	}

	// ------------------------------------------------------------------ rooms

	private static final int DOOR = 0xFF5C3A1E, WITHER = 0xFF1A1A1A, BLOOD = 0xFFE01B1B, UNKNOWN = 0xFF3E3E46;

	private void drawClean(GuiGraphicsExtractor g, int mx, int my, DungeonLayout l) {
		int rs = l.roomSize, gap = l.pitch - l.roomSize;
		// Rooms the world scan found that the map hasn't shown yet, in their kind's color once recognized (grey if not).
		java.util.Map<String, double[]> scanNames = new java.util.LinkedHashMap<>();
		if (scanning()) for (DungeonScan.Cell c : DungeonScan.cells()) {
			if (l.roomAt(l.originX + c.gx() * l.pitch + rs / 2.0, l.originY + c.gy() * l.pitch + rs / 2.0) != null) continue;
			DungeonScan.Room known = DungeonScan.room(c.gx(), c.gy());
			// There's one entrance, and the server's map always shows it: a second one read by the scan is a plain room.
			int col = known == null ? UNKNOWN : known.type().equals("ENTRANCE") ? DungeonLayout.Kind.NORMAL.colour : colorOf(known.type());
			int px = mx + l.originX + c.gx() * l.pitch, py = my + l.originY + c.gy() * l.pitch;
			// One-cell rooms are labelled on their own cell, even if the same room was read in two places.
			if (known != null) scanNames.merge(known.name() + "|" + known.type() + (known.shape().equals("1x1") ? "|" + c.gx() + "," + c.gy() : ""), new double[]{px + rs / 2.0, py + rs / 2.0, 1}, (a, b) -> new double[]{a[0] + b[0], a[1] + b[1], a[2] + 1});
			g.fill(px, py, px + rs, py + rs, col);
			if (c.east() == DungeonScan.Link.ROOM) g.fill(px + rs, py, px + rs + gap, py + rs, col);
			if (c.south() == DungeonScan.Link.ROOM) g.fill(px, py + rs, px + rs, py + rs + gap, col);
			if (c.east() == DungeonScan.Link.ROOM && c.south() == DungeonScan.Link.ROOM) {
				DungeonScan.Cell e = DungeonScan.cells().stream().filter(o -> o.gx() == c.gx() + 1 && o.gy() == c.gy()).findFirst().orElse(null);
				if (e != null && e.south() == DungeonScan.Link.ROOM) g.fill(px + rs, py + rs, px + rs + gap, py + rs + gap, col);
			}
		}
		scanDoors(g, mx, my, l);
		for (DungeonLayout.Room r : l.rooms) {
			DungeonScan.Room known = scanned(r);
			int color = r.state() == DungeonLayout.State.UNSEEN ? (known != null ? colorOf(known.type()) : hinted(l, r)) : l.kindOf(r).colour;
			for (int[] c : r.cells()) {
				int px = mx + l.originX + c[0] * l.pitch, py = my + l.originY + c[1] * l.pitch;
				g.fill(px, py, px + rs, py + rs, color);
				// Joined cells of one room are drawn as one block.
				for (int[] o : r.cells()) {
					if (o[0] == c[0] + 1 && o[1] == c[1]) g.fill(px + rs, py, px + rs + gap, py + rs, color);
					if (o[1] == c[1] + 1 && o[0] == c[0]) g.fill(px, py + rs, px + rs, py + rs + gap, color);
				}
				// The middle of a 2x2 room.
				if (has(r, c[0] + 1, c[1]) && has(r, c[0], c[1] + 1) && has(r, c[0] + 1, c[1] + 1)) g.fill(px + rs, py + rs, px + rs + gap, py + rs + gap, color);
			}
		}
		int dw = Math.max(2, rs / 4);
		// Staff with the scan on only.
		java.util.Set<DungeonLayout.Door> impossible = scanning() ? impossibleDoors(l) : java.util.Set.of();
		for (DungeonLayout.Door d : l.doors) {
			if (impossible.contains(d)) continue;
			int color = switch (d.lock()) {
				case WITHER -> WITHER;
				case BLOOD -> BLOOD;
				default -> d.hint() != null ? d.hint().colour : DOOR;
			};
			int cx = mx + (int) Math.round(d.x()), cy = my + (int) Math.round(d.y());
			g.fill(cx - dw / 2, cy - dw / 2, cx + dw / 2 + 1, cy + dw / 2 + 1, color);
		}
		scanLabels(g, scanNames, rs);
		Font font = Minecraft.getInstance().font;
		for (DungeonLayout.Room r : l.rooms) {
			double[] c = labelSpot(l, r);
			float cx = mx + (float) c[0], cy = my + (float) c[1];
			DungeonLayout.State state = r.state() == DungeonLayout.State.OPEN && Dungeon.clearedHere(r) ? DungeonLayout.State.CLEARED : r.state();
			boolean done = state == DungeonLayout.State.CLEARED || state == DungeonLayout.State.FAILED;
			String puzzle = names.on() && !(done && marks.on()) ? Dungeon.puzzle(r) : null;
			if (puzzle == null && names.on() && !(done && marks.on())) {
				DungeonScan.Room known = scanned(r);
				if (known != null && !known.name().isEmpty() && (allNames.on() && Staff.is() || !known.type().equals("NORMAL") && !known.type().equals("RARE") && !known.type().equals("ENTRANCE"))) puzzle = known.name();
			}
			if (puzzle != null) {
				var pose = g.pose();
				pose.pushMatrix();
				pose.translate(cx, cy);
				pose.scale(0.5f, 0.5f);
				List<String> lines = Draw.wrap(font, puzzle, (int) (rs * 2.2f));
				for (int i = 0; i < lines.size(); i++)
					g.text(font, lines.get(i), -font.width(lines.get(i)) / 2, i * 9 - lines.size() * 9 / 2, 0xFFFFFFFF, true);
				pose.popMatrix();
			} else if (marks.on()) {
				String m = switch (state) {
					case CLEARED -> "§f✔";
					case FAILED -> "§c✖";
					case UNSEEN -> "§7?";
					default -> "";
				};
				if (!m.isEmpty()) g.text(font, m, (int) cx - font.width(m) / 2, (int) cy - 4, 0xFFFFFFFF, true);
			}
		}
	}

	/**
	 * The scan's doors, drawn where the map doesn't draw them itself. At the start of a run the map leaves off the entrance's
	 * door and the shut wither doors beyond it until you're near; the scan fills them in, black for a wither door (coal), red
	 * for the blood door. A door between two rooms the map has is left to the map.
	 */
	private void scanDoors(GuiGraphicsExtractor g, int mx, int my, DungeonLayout l) {
		if (!scanning()) return;
		int rs = l.roomSize, gap = l.pitch - l.roomSize, dw = Math.max(2, rs / 4);
		for (DungeonScan.Cell c : DungeonScan.cells()) {
			for (int side = 0; side < 2; side++) {
				boolean east = side == 0;
				if ((east ? c.east() : c.south()) != DungeonScan.Link.DOOR) continue;
				int bx = east ? c.gx() + 1 : c.gx(), by = east ? c.gy() : c.gy() + 1;
				DungeonLayout.Room ra = l.roomAt(l.originX + c.gx() * l.pitch + rs / 2.0, l.originY + c.gy() * l.pitch + rs / 2.0);
				DungeonLayout.Room rb = l.roomAt(l.originX + bx * l.pitch + rs / 2.0, l.originY + by * l.pitch + rs / 2.0);
				boolean entrance = ra != null && l.kindOf(ra) == DungeonLayout.Kind.ENTRANCE || rb != null && l.kindOf(rb) == DungeonLayout.Kind.ENTRANCE;
				// Two rooms the map has: it knows whether there's a door between them.
				if (!entrance && ra != null && rb != null) continue;
				if (DungeonScan.mapDoor(l, new int[]{c.gx(), c.gy(), east ? 1 : 0, bx, by})) continue;
				int kind = DungeonScan.doorKind(c, east);
				// Beside a room the map has, only a door its blocks really show: the map leaves a shut wither door off until you're near.
				if (!entrance && (ra != null || rb != null) && kind == 0) continue;
				int px = mx + l.originX + c.gx() * l.pitch, py = my + l.originY + c.gy() * l.pitch;
				int color = entrance || kind == 2 ? WITHER : kind == 3 ? BLOOD : 0xFF6A6A72;
				if (east) g.fill(px + rs, py + rs / 2 - dw / 2, px + rs + gap, py + rs / 2 + dw / 2 + 1, color);
				else g.fill(px + rs / 2 - dw / 2, py + rs, px + rs / 2 + dw / 2 + 1, py + rs + gap, color);
			}
		}
	}

	/**
	 * Doors that can't be real: a puzzle, mini boss, trap or fairy room has a single way in, but the server's map can draw
	 * more than one door on one nobody has opened yet. Of those, the door from a room already seen into (the way you came)
	 * is kept, and the rest are left off until the room is opened and the map shows its real doors.
	 */
	private static java.util.Set<DungeonLayout.Door> impossibleDoors(DungeonLayout l) {
		java.util.Set<DungeonLayout.Door> out = new java.util.HashSet<>();
		for (DungeonLayout.Room r : l.rooms) {
			if (r.state() != DungeonLayout.State.UNSEEN) continue;
			switch (l.kindOf(r)) {
				case PUZZLE, MINIBOSS, TRAP, FAIRY -> {
				}
				default -> {
					continue;
				}
			}
			java.util.List<DungeonLayout.Door> mine = new java.util.ArrayList<>();
			for (DungeonLayout.Door d : l.doors) if (d.a() == r.id() || d.b() == r.id()) mine.add(d);
			if (mine.size() < 2) continue;
			// The real door is the one nearest you: the room you stand in, or the fewest doors from it (not counting a way
			// through the dead end itself).
			DungeonLayout.Room here = Dungeon.roomHere();
			java.util.List<DungeonLayout.Door> others = new java.util.ArrayList<>(l.doors);
			others.removeAll(mine);
			DungeonLayout.Door keep = null;
			int best = Integer.MAX_VALUE;
			for (DungeonLayout.Door d : mine) {
				int id = d.a() == r.id() ? d.b() : d.a();
				DungeonLayout.Room other = l.room(id);
				if (other == null || other.state() == DungeonLayout.State.UNSEEN) continue;
				int away = 0;
				if (here != null && here.id() != id) {
					java.util.List<DungeonLayout.Door> way = DungeonLayout.route(others, here.id(), id);
					away = way == null ? 1000 : way.size();
				}
				if (away < best) {
					best = away;
					keep = d;
				}
			}
			// With no seen room beside it there's nothing to say which door is real: all stay.
			if (keep == null) continue;
			for (DungeonLayout.Door d : mine) if (d != keep) out.add(d);
		}
		return out;
	}

	/**
	 * An unopened room's color from the doors into it: the server draws a door in the color of the special room
	 * behind it (pink for the fairy room), so the room takes that color before anyone opens it. Grey otherwise.
	 */
	private static int hinted(DungeonLayout l, DungeonLayout.Room r) {
		for (DungeonLayout.Door d : l.doors)
			if ((d.a() == r.id() || d.b() == r.id()) && d.hint() != null) {
				DungeonLayout.Room other = l.room(d.a() == r.id() ? d.b() : d.a());
				// The hint is about the room it leads into: the unopened side.
				if (other == null || other.state() != DungeonLayout.State.UNSEEN) return d.hint().colour;
			}
		return UNKNOWN;
	}

	/**
	 * Where a room's tick or name goes: its middle, except for an L, whose middle falls in the gap of its crook; there
	 * it goes on the corner cell.
	 */
	private static double[] labelSpot(DungeonLayout l, DungeonLayout.Room r) {
		double[] c = r.centre(l);
		if (r.cells().size() != 3) return c;
		int x0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, y0 = Integer.MAX_VALUE, y1 = Integer.MIN_VALUE;
		for (int[] k : r.cells()) {
			x0 = Math.min(x0, k[0]);
			x1 = Math.max(x1, k[0]);
			y0 = Math.min(y0, k[1]);
			y1 = Math.max(y1, k[1]);
		}
		if (x0 == x1 || y0 == y1) return c;
		// The corner is the cell with a neighbor both across and down.
		for (int[] k : r.cells()) {
			boolean across = false, down = false;
			for (int[] o : r.cells()) {
				if (o[1] == k[1] && Math.abs(o[0] - k[0]) == 1) across = true;
				if (o[0] == k[0] && Math.abs(o[1] - k[1]) == 1) down = true;
			}
			if (across && down) return new double[]{l.originX + k[0] * l.pitch + l.roomSize / 2.0, l.originY + k[1] * l.pitch + l.roomSize / 2.0};
		}
		return c;
	}

	/**
	 * Whether the server's map already knows a cell's doors: the entrance, or any room someone has opened (the map
	 * then draws all of its doors itself, so the scan adds none).
	 */
	private static boolean entranceAt(DungeonLayout l, int gx, int gy) {
		DungeonLayout.Room r = l.roomAt(l.originX + gx * l.pitch + l.roomSize / 2.0, l.originY + gy * l.pitch + l.roomSize / 2.0);
		return r != null && (l.kindOf(r) == DungeonLayout.Kind.ENTRANCE || r.state() != DungeonLayout.State.UNSEEN);
	}

	/** Names of rooms only the scan has found. */
	private void scanLabels(GuiGraphicsExtractor g, java.util.Map<String, double[]> labels, int rs) {
		if (!names.on()) return;
		Font font = Minecraft.getInstance().font;
		for (var e : labels.entrySet()) {
			String[] nt = e.getKey().split("\\|");
			if (nt[0].isEmpty()) continue;
			if (!(allNames.on() && Staff.is()) && (nt[1].equals("NORMAL") || nt[1].equals("RARE") || nt[1].equals("ENTRANCE"))) continue;
			double[] c = e.getValue();
			var pose = g.pose();
			pose.pushMatrix();
			pose.translate((float) (c[0] / c[2]), (float) (c[1] / c[2]));
			pose.scale(0.5f, 0.5f);
			List<String> lines = Draw.wrap(font, nt[0], (int) (rs * 2.2f));
			for (int i = 0; i < lines.size(); i++)
				g.text(font, lines.get(i), -font.width(lines.get(i)) / 2, i * 9 - lines.size() * 9 / 2, 0xFFFFFFFF, true);
			pose.popMatrix();
		}
	}

	/** The room the scan recognized in any of a map room's cells (staff, with the scan on). */
	private DungeonScan.Room scanned(DungeonLayout.Room r) {
		if (!scanning()) return null;
		for (int[] c : r.cells()) {
			DungeonScan.Room k = DungeonScan.room(c[0], c[1]);
			if (k != null) return k;
		}
		return null;
	}

	/** A room kind's map color. */
	private static int colorOf(String type) {
		return switch (type) {
			case "PUZZLE" -> DungeonLayout.Kind.PUZZLE.colour;
			case "TRAP" -> DungeonLayout.Kind.TRAP.colour;
			case "BLOOD" -> DungeonLayout.Kind.BLOOD.colour;
			case "CHAMPION" -> DungeonLayout.Kind.MINIBOSS.colour;
			case "FAIRY" -> DungeonLayout.Kind.FAIRY.colour;
			case "ENTRANCE" -> DungeonLayout.Kind.ENTRANCE.colour;
			default -> DungeonLayout.Kind.NORMAL.colour;
		};
	}

	private static boolean has(DungeonLayout.Room r, int x, int y) {
		for (int[] c : r.cells()) if (c[0] == x && c[1] == y) return true;
		return false;
	}

	/** The map exactly as the server draws it, as one picture, updated only when it changes. */
	private void drawRaw(GuiGraphicsExtractor g, int mx, int my, MapItemSavedData data) {
		int hash = java.util.Arrays.hashCode(data.colors);
		if (raw == null || hash != rawHash) {
			rawHash = hash;
			if (raw == null) {
				raw = new DynamicTexture(() -> "Zenith dungeon map", SIZE, SIZE, false);
				Minecraft.getInstance().getTextureManager().register(RAW, raw);
			}
			var img = raw.getPixels();
			for (int i = 0; i < SIZE * SIZE && i < data.colors.length; i++) {
				int packed = data.colors[i] & 0xFF;
				img.setPixel(i % SIZE, i / SIZE, packed / 4 == 0 ? 0 : MapColor.getColorFromPackedId(packed) | 0xFF000000);
			}
			raw.upload();
		}
		g.blit(RenderPipelines.GUI_TEXTURED, RAW, mx, my, 0f, 0f, SIZE, SIZE, SIZE, SIZE, SIZE, SIZE);
	}

	// ------------------------------------------------------------------ players

	private void drawPlayers(GuiGraphicsExtractor g, Minecraft mc, int mx, int my, MapItemSavedData data, DungeonLayout layout) {
		MapFit fit = Dungeon.fit();
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		if (fit.ready() && mc.level != null) {
			// Everyone in sight, where they really are this frame; you last, on top.
			List<AbstractClientPlayer> players = mc.level.players();
			java.util.Set<Long> drawn = new java.util.HashSet<>();
			for (AbstractClientPlayer p : players) {
				if (p == mc.player || p.isInvisible() || p.getUUID().version() != 4) continue;
				drawn.add(mark(fit, p, pt));
				head(g, mx, my, fit, p, pt, 0xFF2E2E36);
			}
			// Markers on the map with nobody in sight to match them: teammates too far away.
			for (MapDecoration d : data.getDecorations()) {
				double px = Dungeon.pixel(d.x()), py = Dungeon.pixel(d.y());
				boolean near = Math.hypot(px - fit.mapX(mc.player.getX()), py - fit.mapY(mc.player.getZ())) < 3;
				if (near || drawn.stream().anyMatch(k -> Math.hypot((k >> 32) / 10.0 - px, (int) (long) k / 10.0 - py) < 4)) continue;
				arrow(g, mx + (float) px, my + (float) py, d.rot() * 22.5f, 0xFF4FA3FF);
			}
			head(g, mx, my, fit, mc.player, pt, 0xFF55FF55);
		} else {
			for (MapDecoration d : data.getDecorations()) arrow(g, mx + (float) Dungeon.pixel(d.x()), my + (float) Dungeon.pixel(d.y()), d.rot() * 22.5f, 0xFFFFFFFF);
		}
	}

	private static long mark(MapFit fit, Player p, float pt) {
		double x = fit.mapX(Mth.lerp(pt, p.xo, p.getX())), y = fit.mapY(Mth.lerp(pt, p.zo, p.getZ()));
		return ((long) Math.round(x * 10) << 32) | (Math.round(y * 10) & 0xFFFFFFFFL);
	}

	private void head(GuiGraphicsExtractor g, int mx, int my, MapFit fit, AbstractClientPlayer p, float pt, int ring) {
		double x = fit.mapX(Mth.lerp(pt, p.xo, p.getX())), y = fit.mapY(Mth.lerp(pt, p.zo, p.getZ()));
		if (x < -4 || y < -4 || x > SIZE + 4 || y > SIZE + 4) return;
		float yaw = Mth.lerp(pt, p.yRotO, p.getYRot());
		float cx = mx + (float) x, cy = my + (float) y;
		if (!heads.on()) {
			arrow(g, cx, cy, yaw + 180, ring);
			return;
		}
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(cx, cy);
		pose.rotate((float) Math.toRadians(yaw + 180));
		g.fill(-5, -5, 5, 5, ring);
		PlayerFaceExtractor.extractRenderState(g, p.getSkin(), -4, -4, 8);
		// A notch on the side they're facing.
		g.fill(-1, -7, 1, -5, ring);
		pose.popMatrix();
	}

	private static void arrow(GuiGraphicsExtractor g, float cx, float cy, float deg, int color) {
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(cx, cy);
		pose.rotate((float) Math.toRadians(deg));
		for (int i = 0; i < 5; i++) g.fill(-i / 2 - 1, -3 + i, i / 2 + 1, -2 + i, color);
		g.fill(-1, 2, 1, 4, color);
		pose.popMatrix();
	}
}
