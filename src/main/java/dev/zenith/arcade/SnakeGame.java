package dev.zenith.arcade;

import dev.zenith.ui.Anim;
import dev.zenith.ui.Draw;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayDeque;
import java.util.Deque;

/** Snake: an RGB snake on a grid eating apples (and the odd golden apple), getting faster as it grows. */
public final class SnakeGame implements Game {
	private static final int GW = 24, GH = 16;
	private final Deque<int[]> body = new ArrayDeque<>();
	private final Deque<int[]> turns = new ArrayDeque<>();
	private int dx = 1, dy = 0, ax, ay, gx = -1, gy;
	private float step, goldLeft;
	private int score;
	private boolean dead, started, newBest;
	private final Fx.Particles fx = new Fx.Particles();
	private final Fx.Shake shake = new Fx.Shake();

	public SnakeGame() {
		reset();
	}

	private void reset() {
		body.clear();
		for (int i = 0; i < 4; i++) body.addLast(new int[]{6 - i, GH / 2});
		dx = 1;
		dy = 0;
		score = 0;
		dead = false;
		started = false;
		newBest = false;
		turns.clear();
		gx = -1;
		apple();
	}

	private void apple() {
		do {
			ax = Fx.RANDOM.nextInt(GW);
			ay = Fx.RANDOM.nextInt(GH);
		} while (occupied(ax, ay));
	}

	private boolean occupied(int x, int y) {
		for (int[] p : body) if (p[0] == x && p[1] == y) return true;
		return false;
	}

	@Override
	public String title() {
		return "Snake  ·  " + score + (ArcadeData.best("snake") > 0 ? "   Best " + ArcadeData.best("snake") : "");
	}

	private float interval() {
		return Math.max(0.055f, 0.13f - body.size() * 0.0018f);
	}

	private void move() {
		if (!turns.isEmpty()) {
			int[] t = turns.poll();
			dx = t[0];
			dy = t[1];
		}
		int[] head = body.peekFirst();
		int nx = head[0] + dx, ny = head[1] + dy;
		boolean wrapWalls = false;
		if (nx < 0 || ny < 0 || nx >= GW || ny >= GH || occupied(nx, ny) && !(nx == body.peekLast()[0] && ny == body.peekLast()[1])) {
			dead = true;
			shake.kick(8);
			Fx.sound(SoundEvents.PLAYER_HURT, 1f, 0.8f);
			newBest = ArcadeData.score("snake", score);
			return;
		}
		body.addFirst(new int[]{nx, ny});
		boolean ate = nx == ax && ny == ay, gold = nx == gx && ny == gy;
		if (ate || gold) {
			score += gold ? 5 : 1;
			Fx.sound(gold ? SoundEvents.PLAYER_LEVELUP : SoundEvents.GENERIC_EAT.value(), 1f + score * 0.01f, 0.7f);
			if (ate) apple();
			if (gold) {
				gx = -1;
				for (int i = 0; i < 3; i++) body.addLast(body.peekLast().clone());
			}
			if (gx < 0 && Fx.RANDOM.nextInt(7) == 0) {
				do {
					gx = Fx.RANDOM.nextInt(GW);
					gy = Fx.RANDOM.nextInt(GH);
				} while (occupied(gx, gy) || gx == ax && gy == ay);
				goldLeft = 6f;
			}
			bursts = gold ? 2 : 1;
			lastEat = new int[]{nx, ny};
		} else body.removeLast();
	}

	private int bursts;
	private int[] lastEat;

	@Override
	public void render(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my, float dt) {
		int cell = Math.min((w - 20) / GW, (h - 30) / GH);
		int bw = cell * GW, bh = cell * GH;
		float[] s = shake.offset(dt);
		int ox = x + (w - bw) / 2 + Math.round(s[0]), oy = y + (h - bh) / 2 + 6 + Math.round(s[1]);
		Fx.rgbBox(g, ox - 3, oy - 3, bw + 6, bh + 6, 0xF0101018, 0, 2);
		for (int i = 0; i < GW; i++)
			for (int j = 0; j < GH; j++)
				if ((i + j) % 2 == 0) Draw.rect(g, ox + i * cell, oy + j * cell, cell, cell, 0xFF14141E);
		if (started && !dead) {
			step += dt;
			while (step >= interval() && !dead) {
				step -= interval();
				move();
			}
			if (gx >= 0 && (goldLeft -= dt) <= 0) gx = -1;
		}
		// apples
		float pulse = 1f + 0.12f * (float) Math.sin(Fx.time() * 6);
		float as = cell / 16f * pulse;
		Fx.item(g, new ItemStack(Items.APPLE), ox + ax * cell + cell / 2f - 8 * as, oy + ay * cell + cell / 2f - 8 * as, as);
		if (gx >= 0 && (goldLeft > 1.5f || ((int) (goldLeft * 8)) % 2 == 0))
			Fx.item(g, new ItemStack(Items.GOLDEN_APPLE), ox + gx * cell + cell / 2f - 8 * as, oy + gy * cell + cell / 2f - 8 * as, as);
		// snake: RGB from head to tail, with eyes on the head
		int i = 0, n = body.size();
		for (int[] p : body) {
			int c = Fx.rgb(i / (float) Math.max(12, n) * 0.8f);
			int pad = i == 0 ? 0 : 1;
			Draw.rect(g, ox + p[0] * cell + pad, oy + p[1] * cell + pad, cell - pad * 2, cell - pad * 2, dead ? Anim.lerpColor(c, 0xFF555555, 0.6f) : c);
			Draw.rect(g, ox + p[0] * cell + pad, oy + p[1] * cell + pad, cell - pad * 2, Math.max(1, cell / 5), 0x40FFFFFF);
			i++;
		}
		int[] hd = body.peekFirst();
		int ex = ox + hd[0] * cell, ey = oy + hd[1] * cell, e = Math.max(2, cell / 5);
		int[][] eyes = dx != 0 ? new int[][]{{dx > 0 ? cell - e * 2 : e, e}, {dx > 0 ? cell - e * 2 : e, cell - e * 2}} : new int[][]{{e, dy > 0 ? cell - e * 2 : e}, {cell - e * 2, dy > 0 ? cell - e * 2 : e}};
		for (int[] eye : eyes) {
			Draw.rect(g, ex + eye[0], ey + eye[1], e, e, 0xFFFFFFFF);
			Draw.rect(g, ex + eye[0] + e / 2, ey + eye[1] + e / 2, Math.max(1, e / 2), Math.max(1, e / 2), 0xFF000000);
		}
		if (bursts > 0 && lastEat != null) {
			fx.burst(ox + lastEat[0] * cell + cell / 2f, oy + lastEat[1] * cell + cell / 2f, 14 * bursts, 0, 70, 3);
			fx.text(ox + lastEat[0] * cell + cell / 2f, oy + lastEat[1] * cell, bursts > 1 ? "+5" : "+1", 0);
			bursts = 0;
		}
		fx.draw(g, dt);
		if (!started) {
			Fx.rainbowText(g, "SNAKE", x + w / 2f, oy + bh / 2f - 30, 3f, true);
			Fx.text(g, "Arrows or WASD to start", x + w / 2f, oy + bh / 2f + 6, 1f, 0xFFFFFFFF, 0, true);
		}
		if (dead) {
			Draw.rect(g, ox, oy, bw, bh, 0x99000000);
			Fx.rainbowText(g, "GAME OVER", x + w / 2f, oy + bh / 2f - 30, 2.5f, true);
			Fx.text(g, "Score " + score + (newBest ? "  ·  NEW BEST!" : ""), x + w / 2f, oy + bh / 2f, 1.2f, newBest ? Fx.rgb(0.1f) : 0xFFFFFFFF, 0, true);
			Fx.text(g, "Space to play again", x + w / 2f, oy + bh / 2f + 18, 1f, 0xFFB0B0C0, 0, true);
		}
	}

	@Override
	public boolean key(int key) {
		if (dead) {
			if (key == 32 || key == 257) reset();
			return true;
		}
		int[] d = switch (key) {
			case 265, 87 -> new int[]{0, -1};
			case 264, 83 -> new int[]{0, 1};
			case 263, 65 -> new int[]{-1, 0};
			case 262, 68 -> new int[]{1, 0};
			default -> null;
		};
		if (d == null) return false;
		int[] last = turns.isEmpty() ? new int[]{dx, dy} : turns.peekLast();
		if (d[0] == -last[0] && d[1] == -last[1] || d[0] == last[0] && d[1] == last[1]) {
			started = true;
			return true;
		}
		if (turns.size() < 3) turns.add(d);
		started = true;
		return true;
	}
}
