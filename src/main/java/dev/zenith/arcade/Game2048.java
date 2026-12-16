package dev.zenith.arcade;

import dev.zenith.ui.Anim;
import dev.zenith.ui.Draw;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/** 2048 with ores: cobblestone merges up through coal, iron, gold, diamond to netherite and beyond. Tiles slide and pop. */
public final class Game2048 implements Game {
	private static final Item[] ITEMS = {Items.COBBLESTONE, Items.COAL, Items.COPPER_INGOT, Items.IRON_INGOT, Items.REDSTONE, Items.LAPIS_LAZULI,
			Items.GOLD_INGOT, Items.EMERALD, Items.DIAMOND, Items.NETHERITE_SCRAP, Items.NETHERITE_INGOT, Items.NETHER_STAR, Items.DRAGON_EGG, Items.ENCHANTED_GOLDEN_APPLE};
	private static final int[] COLORS = {0xFF6E6E78, 0xFF3A3A44, 0xFFB86A3C, 0xFFC8C8D0, 0xFFC42A2A, 0xFF2A4EC4, 0xFFF0C030, 0xFF2AC46A, 0xFF4AE0E0, 0xFF5A3A36, 0xFF4A3A4A, 0xFFE8E8FF, 0xFF8A2AC4, 0xFFFF60D0};

	private static final class Tile {
		int level, x, y;
		float fx, fy, pop, appear = 1;
		boolean merged;
	}

	private final List<Tile> tiles = new ArrayList<>();
	private float anim = 1;
	private long score;
	private boolean over, won, keep, newBest;
	private final Fx.Particles fx = new Fx.Particles();
	private final List<int[]> bursts = new ArrayList<>();

	public Game2048() {
		spawn();
		spawn();
	}

	@Override
	public String title() {
		return "2048: Ores  ·  " + score + (ArcadeData.best("2048") > 0 ? "   Best " + ArcadeData.best("2048") : "");
	}

	private Tile at(int x, int y) {
		for (Tile t : tiles) if (t.x == x && t.y == y) return t;
		return null;
	}

	private void spawn() {
		List<int[]> free = new ArrayList<>();
		for (int x = 0; x < 4; x++) for (int y = 0; y < 4; y++) if (at(x, y) == null) free.add(new int[]{x, y});
		if (free.isEmpty()) return;
		int[] p = free.get(Fx.RANDOM.nextInt(free.size()));
		Tile t = new Tile();
		t.level = Fx.RANDOM.nextInt(10) == 0 ? 1 : 0;
		t.x = p[0];
		t.y = p[1];
		t.fx = p[0];
		t.fy = p[1];
		t.appear = 0;
		tiles.add(t);
	}

	private void move(int dx, int dy) {
		if (over || won && !keep) return;
		for (Tile t : tiles) {
			t.fx = t.x;
			t.fy = t.y;
			t.merged = false;
		}
		boolean moved = false;
		List<Tile> remove = new ArrayList<>();
		int gained = 0;
		int[] order = {0, 1, 2, 3};
		if (dx > 0 || dy > 0) order = new int[]{3, 2, 1, 0};
		for (int a : order)
			for (int b = 0; b < 4; b++) {
				int x = dx != 0 ? a : b, y = dx != 0 ? b : a;
				Tile t = at(x, y);
				if (t == null || remove.contains(t)) continue;
				int nx = x, ny = y;
				while (true) {
					int tx = nx + dx, ty = ny + dy;
					if (tx < 0 || ty < 0 || tx > 3 || ty > 3) break;
					Tile o = at(tx, ty);
					if (o != null && !remove.contains(o)) {
						if (o.level == t.level && !o.merged && !t.merged) {
							o.level++;
							o.merged = true;
							o.pop = 0.25f;
							remove.add(t);
							t.x = tx;
							t.y = ty;
							gained += 2 << o.level;
							bursts.add(new int[]{tx, ty, o.level});
							moved = true;
						}
						break;
					}
					nx = tx;
					ny = ty;
				}
				if (!remove.contains(t) && (nx != x || ny != y)) {
					t.x = nx;
					t.y = ny;
					moved = true;
				}
			}
		tiles.removeAll(remove);
		if (!moved) return;
		score += gained;
		anim = 0;
		spawn();
		Fx.sound(gained > 0 ? SoundEvents.NOTE_BLOCK_PLING.value() : SoundEvents.STONE_BUTTON_CLICK_ON, gained > 0 ? 0.8f + Math.min(1.2f, gained / 2048f * 4) : 1.6f, 0.5f);
		for (Tile t : tiles) if (t.level >= 10 && !won && !keep) {
			won = true;
			Fx.sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
		}
		if (!canMove()) {
			over = true;
			newBest = ArcadeData.score("2048", score);
			Fx.sound(SoundEvents.ANVIL_LAND, 0.8f, 0.6f);
		} else ArcadeData.score("2048", score);
	}

	private boolean canMove() {
		if (tiles.size() < 16) return true;
		for (Tile t : tiles) {
			Tile r = at(t.x + 1, t.y), d = at(t.x, t.y + 1);
			if (r != null && r.level == t.level || d != null && d.level == t.level) return true;
		}
		return false;
	}

	@Override
	public void render(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my, float dt) {
		int size = Math.min(w - 40, h - 40), cell = (size - 10) / 4, gap = 6;
		int bs = cell * 4 + gap * 5, ox = x + (w - bs) / 2, oy = y + (h - bs) / 2;
		Fx.rgbBox(g, ox - 3, oy - 3, bs + 6, bs + 6, 0xF0141420, 0.2f, 2);
		for (int i = 0; i < 4; i++) for (int j = 0; j < 4; j++) Draw.round(g, ox + gap + i * (cell + gap), oy + gap + j * (cell + gap), cell, cell, 4, 0xFF20202E);
		anim = Math.min(1, anim + dt / 0.11f);
		float e = 1 - (1 - anim) * (1 - anim);
		for (Tile t : tiles) {
			if (anim >= 1) t.appear = Math.min(1, t.appear + dt * 7);
			t.pop = Math.max(0, t.pop - dt * 1.5f);
			float px = t.fx + (t.x - t.fx) * e, py = t.fy + (t.y - t.fy) * e;
			float scale = t.appear * (1 + t.pop * 0.6f);
			if (scale < 0.05f) continue;
			int cs = Math.round(cell * Math.max(0, scale));
			int tx = Math.round(ox + gap + px * (cell + gap) + (cell - cs) / 2f), ty = Math.round(oy + gap + py * (cell + gap) + (cell - cs) / 2f);
			int col = COLORS[Math.min(t.level, COLORS.length - 1)];
			Draw.round(g, tx, ty, cs, cs, 4, col);
			Draw.round(g, tx, ty, cs, cs / 3, 4, 0x30FFFFFF);
			if (t.level >= 8) Fx.rgbBox(g, tx, ty, cs, cs, 0x00000000, t.level * 0.1f, 1);
			float is = cs / 16f * 0.62f;
			Fx.item(g, new ItemStack(ITEMS[Math.min(t.level, ITEMS.length - 1)]), tx + cs / 2f - 8 * is, ty + cs / 2f - 8 * is - cs * 0.06f, is);
			Fx.text(g, String.valueOf(2 << t.level), tx + cs / 2f, ty + cs - 10, Math.max(0.6f, cs / 60f), 0xFFFFFFFF, 0, true);
		}
		for (int[] b : bursts) {
			float bx = ox + gap + b[0] * (cell + gap) + cell / 2f, by = oy + gap + b[1] * (cell + gap) + cell / 2f;
			fx.burst(bx, by, 6 + b[2] * 2, b[2] >= 7 ? 0 : COLORS[Math.min(b[2], COLORS.length - 1)], 60 + b[2] * 6, 3);
			if (b[2] >= 6) fx.text(bx, by - cell / 2f, "+" + (2 << b[2]), 0);
		}
		bursts.clear();
		fx.draw(g, dt);
		if (won && !keep || over) {
			Draw.rect(g, ox, oy, bs, bs, 0xAA000000);
			Fx.rainbowText(g, over ? "NO MOVES" : "NETHERITE!", x + w / 2f, oy + bs / 2f - 26, 2.4f, true);
			Fx.text(g, "Score " + score + (newBest ? "  ·  NEW BEST!" : ""), x + w / 2f, oy + bs / 2f + 4, 1.1f, 0xFFFFFFFF, 0, true);
			Fx.text(g, over ? "Space: new game" : "Space: keep going   ·   N: new game", x + w / 2f, oy + bs / 2f + 20, 1f, 0xFFB0B0C0, 0, true);
		}
		Fx.text(g, "Arrows / WASD to slide  ·  N: new game", x + w / 2f, oy + bs + 8, 0.8f, 0x88FFFFFF, 0, false);
	}

	@Override
	public boolean key(int key) {
		if ((over) && (key == 32 || key == 257) || key == 78) {
			tiles.clear();
			score = 0;
			over = won = keep = newBest = false;
			spawn();
			spawn();
			return true;
		}
		if (won && !keep && key == 32) {
			keep = true;
			return true;
		}
		switch (key) {
			case 265, 87 -> move(0, -1);
			case 264, 83 -> move(0, 1);
			case 263, 65 -> move(-1, 0);
			case 262, 68 -> move(1, 0);
			default -> {
				return false;
			}
		}
		return true;
	}
}
