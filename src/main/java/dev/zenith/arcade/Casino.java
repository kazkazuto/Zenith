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

/**
 * The Block Casino: a slot machine (3, 4 or 5 reels) that gambles your blocks. The most of one symbol on the line
 * pays: two of a kind gives a little back, three or more pays big, rarer ores pay more, five nether stars is the
 * jackpot. Pays back about 95% over time, like a real machine.
 */
final class Casino {
	private static final Item[] SYM = {Items.COAL, Items.IRON_INGOT, Items.GOLD_INGOT, Items.REDSTONE, Items.LAPIS_LAZULI, Items.EMERALD, Items.DIAMOND, Items.NETHERITE_INGOT, Items.NETHER_STAR};
	private static final String[] NAMES = {"Coal", "Iron", "Gold", "Redstone", "Lapis", "Emerald", "Diamond", "Netherite", "Nether Star"};
	private static final double[] WEIGHT = {30, 24, 18, 16, 14, 9, 6, 3, 1.2};
	private static final double[] BASE = {1, 1.3, 1.8, 2, 2.5, 4, 7, 15, 50};
	private static final double[][] MULT = {null, null, null, {0, 0, 0.5, 6}, {0, 0, 0.35, 3, 20}, {0, 0, 0.25, 1.6, 10, 60}};
	private static final double[] SCALE = {0, 0, 0, 1.58, 1.0, 0.79};
	private static final long[] BETS = {10, 50, 100, 500, 1_000, 5_000, 10_000, 50_000, 100_000, 1_000_000, 10_000_000, 100_000_000, 1_000_000_000L};

	private final ClickerGame game;
	private final int[][] strip = new int[5][40];
	private final float[] pos = new float[5], speed = new float[5];
	private final int[] target = new int[5];
	private final boolean[] stopped = {true, true, true, true, true};
	private float stopAt, spinTime, winShow, lights, coinTimer, countUp;
	private double lastWin, lastBet, shownWin;
	private int bigness;
	private boolean spinning, auto;
	private final List<int[]> buttons = new ArrayList<>();
	private final List<float[]> coins = new ArrayList<>();
	private int winSym = -1, winCount;

	Casino(ClickerGame game) {
		this.game = game;
		for (int r = 0; r < 5; r++) for (int i = 0; i < strip[r].length; i++) strip[r][i] = pick();
	}

	private static int pick() {
		double tot = 0;
		for (double w : WEIGHT) tot += w;
		double v = Fx.RANDOM.nextDouble() * tot;
		for (int i = 0; i < WEIGHT.length; i++) {
			v -= WEIGHT[i];
			if (v < 0) return i;
		}
		return 0;
	}

	private int reels() {
		return Math.max(3, Math.min(5, game.data().reels));
	}

	private long bet() {
		return Math.max(1, game.data().bet);
	}

	private void spin() {
		if (spinning) return;
		long bet = bet();
		if (game.blocks() < bet) {
			Fx.sound(SoundEvents.VILLAGER_NO, 1f, 0.6f);
			auto = false;
			return;
		}
		game.spend(bet);
		lastBet = bet;
		spinning = true;
		spinTime = 0;
		winShow = 0;
		winSym = -1;
		game.data().spins++;
		int n = reels();
		for (int r = 0; r < n; r++) {
			target[r] = pick();
			stopped[r] = false;
			speed[r] = 26 + r * 2;
		}
		Fx.sound(SoundEvents.LEVER_CLICK, 0.8f, 0.8f);
		Fx.sound(SoundEvents.PISTON_EXTEND, 1.6f, 0.4f);
	}

	private void settle() {
		int n = reels();
		int[] count = new int[SYM.length];
		for (int r = 0; r < n; r++) count[target[r]]++;
		double best = 0;
		int bs = -1;
		for (int s = 0; s < SYM.length; s++)
			if (count[s] >= 2) {
				double p = BASE[s] * MULT[n][count[s]] * SCALE[n];
				if (p > best) {
					best = p;
					bs = s;
				}
			}
		spinning = false;
		lastWin = Math.floor(lastBet * best);
		winSym = bs;
		winCount = bs >= 0 ? count[bs] : 0;
		shownWin = 0;
		countUp = 0;
		if (lastWin > 0) {
			game.add(lastWin);
			game.data().bestWin = Math.max(game.data().bestWin, lastWin);
			winShow = 4;
			bigness = best >= 100 ? 3 : best >= 20 ? 2 : best >= 5 ? 1 : 0;
			if (bigness >= 1) Fx.sound(bigness >= 3 ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.PLAYER_LEVELUP, bigness >= 2 ? 1f : 1.4f, 0.8f);
			else Fx.sound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.2f, 0.6f);
			for (int i = 0; i < 8 + bigness * 40; i++) coins.add(new float[]{0.5f, 0.55f, (Fx.RANDOM.nextFloat() - 0.5f) * (0.6f + bigness * 0.3f), -(0.3f + Fx.RANDOM.nextFloat() * (0.5f + bigness * 0.25f)), 0, Fx.RANDOM.nextInt(3)});
		} else {
			bigness = -1;
			Fx.sound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.6f, 0.5f);
		}
		if (auto) stopAt = 0.9f;
	}

	void render(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my, float dt) {
		buttons.clear();
		int n = reels();
		int cell = Math.max(14, Math.min(54, Math.min((w - 220) / n, (h - 128) / 3)));
		int mw = cell * n + 8 * (n - 1) + 40, mh = cell * 3 + 64;
		int ox = x + Math.max(150, (w - mw) / 2 - 20), oy = y + 4;
		lights += dt;
		// the machine: dark body, chase lights round the edge
		Draw.round(g, ox - 6, oy - 6, mw + 12, mh + 12, 10, 0xFF0E0E16);
		Fx.rgbBox(g, ox - 4, oy - 4, mw + 8, mh + 8, 0xFF16161F, lights * 0.3f, 3);
		int bulbs = 28;
		for (int i = 0; i < bulbs; i++) {
			float t = i / (float) bulbs;
			int lx, ly;
			if (t < 0.25f) { lx = ox + Math.round(t * 4 * mw); ly = oy - 2; }
			else if (t < 0.5f) { lx = ox + mw; ly = oy + Math.round((t - 0.25f) * 4 * mh); }
			else if (t < 0.75f) { lx = ox + mw - Math.round((t - 0.5f) * 4 * mw); ly = oy + mh; }
			else { lx = ox; ly = oy + mh - Math.round((t - 0.75f) * 4 * mh); }
			boolean on = ((int) (lights * (spinning ? 18 : winShow > 0 ? 24 : 6)) + i) % 3 == 0;
			Draw.round(g, lx - 2, ly - 2, 5, 5, 2, on ? Fx.rgb(t) : 0xFF2A2A34);
		}
		Fx.rainbowText(g, "BLOCK CASINO", ox + mw / 2f, oy + 4, 1.6f, true);
		int rx0 = ox + 20, ry0 = oy + 26;
		for (int r = 0; r < n; r++) {
			int rx = rx0 + r * (cell + 8);
			Draw.rect(g, rx - 2, ry0 - 2, cell + 4, cell * 3 + 4, 0xFF2A2A36);
			for (int k = 0; k < 3; k++) Draw.rect(g, rx, ry0 + k * cell, cell, cell, Anim.lerpColor(0xFFF2EEE6, 0xFFD8D2C6, Math.abs(k - 1) * 0.6f));
			if (r < n && !stopped[r]) {
				pos[r] += speed[r] * dt;
				if (spinTime > 0.7f + r * 0.35f) {
					// land on the target: set the strip so the target sits in the middle when it stops
					stopped[r] = true;
					int base = (int) Math.floor(pos[r]) + 2;
					strip[r][Math.floorMod(base, strip[r].length)] = target[r];
					pos[r] = base - 1;
					Fx.sound(SoundEvents.STONE_BUTTON_CLICK_ON, 0.7f + r * 0.1f, 0.7f);
					if (r == n - 1) settle();
				} else if (((int) (pos[r] * 1)) != ((int) ((pos[r] - speed[r] * dt) * 1)) && r == 0) Fx.sound(SoundEvents.NOTE_BLOCK_HAT.value(), 1.8f, 0.15f);
			}
			g.enableScissor(rx, ry0, rx + cell, ry0 + cell * 3);
			float p = pos[r];
			int first = (int) Math.floor(p);
			float frac = p - first;
			for (int k = -1; k < 4; k++) {
				int sym = strip[r][Math.floorMod(first + k, strip[r].length)];
				float sy = ry0 + (k - frac) * cell;
				float sc = cell / 16f * 0.7f;
				boolean lit = !spinning && winShow > 0 && k == 1 && Math.abs(frac) < 0.01f && sym == winSym;
				if (lit) Draw.rect(g, rx, Math.round(sy), cell, cell, Anim.withAlpha(Fx.rgb(r * 0.15f), 0.45f + 0.25f * (float) Math.sin(Fx.time() * 10)));
				float bob = lit ? (float) Math.sin(Fx.time() * 8 + r) * 3 : 0;
				Fx.item(g, new ItemStack(SYM[sym]), rx + cell / 2f - 8 * sc, sy + cell / 2f - 8 * sc + bob, sc);
				if (!stopped[r]) Draw.rect(g, rx, Math.round(sy), cell, cell, 0x30FFFFFF);
			}
			g.disableScissor();
		}
		// pay line
		int ly = ry0 + cell + cell / 2;
		for (int i = rx0 - 10; i < rx0 + n * (cell + 8); i += 4) Draw.rect(g, i, ly, 2, 1, Anim.withAlpha(0xFFFF3050, 0.8f));
		Draw.rect(g, rx0 - 14, ly - 4, 6, 9, 0xFFFF3050);
		Draw.rect(g, rx0 + n * (cell + 8) - 4, ly - 4, 6, 9, 0xFFFF3050);
		if (spinning) {
			spinTime += dt;
		}
		if (stopAt > 0 && (stopAt -= dt) <= 0 && auto) spin();
		// result
		int ty = oy + mh - 30;
		if (winShow > 0 && lastWin > 0) {
			winShow -= dt;
			countUp = Math.min(1, countUp + dt * 1.5f);
			shownWin = lastWin * (1 - (1 - countUp) * (1 - countUp));
			String head = bigness >= 3 ? "JACKPOT!!" : bigness == 2 ? "MEGA WIN!" : bigness == 1 ? "BIG WIN!" : "WIN";
			float sc = bigness >= 2 ? 2f + 0.15f * (float) Math.sin(Fx.time() * 12) : 1.4f;
			Fx.rainbowText(g, head + " +" + Fx.num(shownWin), ox + mw / 2f, ty - (bigness >= 2 ? 6 : 0), sc, true);
			if (winSym >= 0) Fx.text(g, winCount + "x " + NAMES[winSym], ox + mw / 2f, ty + 18, 0.85f, 0xFFFFD34D, 0, false);
		} else if (!spinning && bigness == -1) {
			Fx.text(g, "No luck: -" + Fx.num(lastBet), ox + mw / 2f, ty + 2, 1f, 0xFFE06060, 0, true);
		} else if (!spinning) Fx.text(g, "Space or the lever to spin", ox + mw / 2f, ty + 2, 1f, 0xFFB0B0C0, 0, true);
		// lever
		int lx = ox + mw + 14, lyy = oy + 30;
		float pull = spinning ? Math.max(0, 1 - spinTime * 3) : 0;
		Draw.rect(g, lx, lyy + 10, 6, 60, 0xFF606070);
		int knobY = lyy + Math.round(pull * 50);
		Draw.rect(g, lx + 2, knobY + 6, 2, lyy + 40 - knobY, 0xFFB0B0C0);
		Draw.round(g, lx - 4, knobY, 14, 14, 7, 0xFFE03040);
		Draw.round(g, lx - 1, knobY + 2, 5, 5, 2, 0x90FFFFFF);
		buttons.add(new int[]{lx - 6, lyy, 20, 80, 1});
		// controls: bet on the left of the machine, reels and auto on the right
		int cy = oy + mh + 10;
		int bw = 22;
		control(g, ox, cy, bw, "-", 2, mx, my);
		Draw.round(g, ox + bw + 4, cy, 110, 18, 4, 0xFF1C1C28);
		Fx.text(g, "Bet " + Fx.num(bet()), ox + bw + 4 + 55, cy + 5, 1f, game.blocks() >= bet() ? 0xFFFFD34D : 0xFFE06060, 0, false);
		control(g, ox + bw + 118, cy, bw, "+", 3, mx, my);
		control(g, ox + bw * 2 + 124, cy, 36, "Max", 4, mx, my);
		int rx = ox + bw * 2 + 170;
		Fx.text(g, "Reels", rx, cy + 5, 0.9f, 0xFFB0B0C0, -1, false);
		for (int k = 3; k <= 5; k++) {
			boolean on = n == k;
			int kx = rx + 30 + (k - 3) * 22;
			if (on) Fx.rgbBox(g, kx, cy, 20, 18, 0xFF2A2A40, k * 0.1f, 1);
			else Draw.round(g, kx, cy, 20, 18, 3, 0xFF1C1C28);
			Fx.text(g, String.valueOf(k), kx + 10, cy + 5, 1f, 0xFFFFFFFF, 0, false);
			if (!spinning) buttons.add(new int[]{kx, cy, 20, 18, 10 + k});
		}
		control(g, rx + 100, cy, 50, auto ? "Auto: On" : "Auto", 5, mx, my);
		int big = ox + mw + 34;
		boolean can = !spinning && game.blocks() >= bet();
		if (can) Fx.rgbBox(g, big, oy + 40, 60, 40, 0xFF3A1E5A, lights * 0.4f, 2);
		else Draw.round(g, big, oy + 40, 60, 40, 4, 0xFF22222E);
		Fx.text(g, spinning ? "..." : "SPIN", big + 30, oy + 54, 1.3f, can ? 0xFFFFFFFF : 0xFF7A7A8A, 0, true);
		buttons.add(new int[]{big, oy + 40, 60, 40, 1});
		// pay table
		int px = x + 8, py = y + 6;
		Fx.text(g, "PAYS (x bet, " + n + " reels)", px, py, 0.75f, 0xFFB0B0C0, -1, false);
		for (int s = SYM.length - 1; s >= 0; s--) {
			int row = SYM.length - 1 - s;
			Fx.item(g, new ItemStack(SYM[s]), px, py + 10 + row * 13, 0.7f);
			StringBuilder sb = new StringBuilder();
			for (int k = 2; k <= n; k++) sb.append(k).append(":").append(Fx.num(Math.round(BASE[s] * MULT[n][k] * SCALE[n] * 100) / 100.0)).append("  ");
			Fx.text(g, sb.toString(), px + 14, py + 12 + row * 13, 0.65f, 0xFFD0D0E0, -1, false);
		}
		Fx.text(g, "Spins " + game.data().spins + "  ·  Best win " + Fx.num(game.data().bestWin), px, py + 14 + SYM.length * 13, 0.65f, 0xFF9090A0, -1, false);
		// coins fountain
		for (var it = coins.iterator(); it.hasNext(); ) {
			float[] c = it.next();
			c[0] += c[2] * dt;
			c[1] += c[3] * dt;
			c[3] += 1.2f * dt;
			c[4] += dt;
			if (c[1] > 1.2f || c[4] > 3) {
				it.remove();
				continue;
			}
			Item it2 = c[5] == 0 ? Items.GOLD_NUGGET : c[5] == 1 ? Items.EMERALD : Items.DIAMOND;
			Fx.item(g, new ItemStack(it2), x + c[0] * w, y + c[1] * h, 0.9f);
		}
	}

	private void control(GuiGraphicsExtractor g, int x, int y, int w, String label, int code, int mx, int my) {
		boolean over = mx >= x && mx < x + w && my >= y && my < y + 18;
		Draw.round(g, x, y, w, 18, 4, over ? 0xFF34344A : 0xFF22222E);
		Fx.text(g, label, x + w / 2f, y + 5, 1f, 0xFFFFFFFF, 0, false);
		buttons.add(new int[]{x, y, w, 18, code});
	}

	boolean click(double mx, double my, int button) {
		for (int[] b : buttons) {
			if (mx < b[0] || mx >= b[0] + b[2] || my < b[1] || my >= b[1] + b[3]) continue;
			var d = game.data();
			switch (b[4]) {
				case 1 -> spin();
				case 2 -> d.bet = (int) Math.min(Integer.MAX_VALUE, prevBet(d.bet));
				case 3 -> d.bet = (int) Math.min(Integer.MAX_VALUE, nextBet(d.bet));
				case 4 -> {
					long best = BETS[0];
					for (long v : BETS) if (v <= game.blocks()) best = v;
					d.bet = (int) Math.min(Integer.MAX_VALUE, best);
				}
				case 5 -> {
					auto = !auto;
					if (auto && !spinning) spin();
				}
				case 13, 14, 15 -> d.reels = b[4] - 10;
				default -> {
				}
			}
			Fx.sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.4f, 0.4f);
			return true;
		}
		return false;
	}

	private static long nextBet(long v) {
		for (long b : BETS) if (b > v) return b;
		return BETS[BETS.length - 1];
	}

	private static long prevBet(long v) {
		long p = BETS[0];
		for (long b : BETS) if (b < v) p = b;
		return p;
	}

	boolean scroll(double amount) {
		var d = game.data();
		d.bet = (int) Math.min(Integer.MAX_VALUE, amount > 0 ? nextBet(d.bet) : prevBet(d.bet));
		return true;
	}

	boolean key(int key) {
		if (key == 32 || key == 257) {
			spin();
			return true;
		}
		return false;
	}
}
