package dev.zenith.arcade;

import dev.zenith.ui.Anim;
import dev.zenith.ui.Draw;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.List;

/** Flappy Phantom: a phantom flapping through gaps in obsidian pillars under the night sky. */
public final class FlappyGame implements Game {
	private static final Identifier OBSIDIAN = Identifier.withDefaultNamespace("textures/block/crying_obsidian.png");
	private static final Identifier STONE = Identifier.withDefaultNamespace("textures/block/end_stone_bricks.png");
	private float py, vy, scroll, spawnIn, flapAnim, dead;
	private int score;
	private boolean started, over, newBest;
	private final List<float[]> pillars = new ArrayList<>(); // x, gapCentre, scored
	private final Fx.Particles fx = new Fx.Particles();
	private final Fx.Shake shake = new Fx.Shake();
	private final float[][] stars = new float[60][3];

	public FlappyGame() {
		for (float[] s : stars) {
			s[0] = Fx.RANDOM.nextFloat();
			s[1] = Fx.RANDOM.nextFloat() * 0.7f;
			s[2] = Fx.RANDOM.nextFloat();
		}
		reset();
	}

	private void reset() {
		py = 0.45f;
		vy = 0;
		score = 0;
		started = over = newBest = false;
		pillars.clear();
		spawnIn = 0.4f;
		dead = 0;
	}

	@Override
	public String title() {
		return "Flappy Phantom  ·  " + score + (ArcadeData.best("flappy") > 0 ? "   Best " + ArcadeData.best("flappy") : "");
	}

	private void flap() {
		if (over) {
			if (dead > 0.6f) reset();
			return;
		}
		started = true;
		vy = -0.62f;
		flapAnim = 1;
		Fx.sound(SoundEvents.PHANTOM_FLAP, 1.3f + Fx.RANDOM.nextFloat() * 0.2f, 0.5f);
	}

	@Override
	public void render(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my, float dt) {
		float[] s = shake.offset(dt);
		int ox = x + Math.round(s[0]), oy = y + Math.round(s[1]);
		// sky
		for (int i = 0; i < h; i += 4) Draw.rect(g, x, y + i, w, 4, Anim.lerpColor(0xFF0A0A26, 0xFF3A1E5A, i / (float) h));
		for (float[] st : stars) {
			float tw = 0.5f + 0.5f * (float) Math.sin(Fx.time() * 3 + st[2] * 20);
			Draw.rect(g, x + Math.round(((st[0] - scroll * 0.02f) % 1 + 1) % 1 * w), y + Math.round(st[1] * h), 1, 1, Anim.withAlpha(0xFFFFFFFF, 0.3f + 0.7f * tw));
		}
		Draw.round(g, x + w - 70, y + 20, 26, 26, 13, 0xFFEFEFD8);
		Draw.round(g, x + w - 62, y + 24, 24, 24, 12, 0xFF201A40);
		// hills
		for (int k = 0; k < 2; k++) {
			float sp = k == 0 ? 0.15f : 0.35f;
			int col = k == 0 ? 0xFF1A1438 : 0xFF120E28;
			for (int i = 0; i < w; i += 3) {
				double v = Math.sin((i + scroll * sp * w) / (k == 0 ? 90.0 : 55.0)) * (k == 0 ? 18 : 12) + Math.sin((i + scroll * sp * w) / 23.0) * 4;
				int hh = (int) ((k == 0 ? 50 : 30) + v);
				Draw.rect(g, x + i, y + h - hh, 3, hh, col);
			}
		}
		float speed = 0.32f + Math.min(0.25f, score * 0.006f);
		float gap = Math.max(0.24f, 0.33f - score * 0.002f);
		if (started && !over) {
			vy += 1.9f * dt;
			py += vy * dt;
			scroll += speed * dt;
			spawnIn -= dt;
			if (spawnIn <= 0) {
				spawnIn = 1.35f;
				pillars.add(new float[]{1.1f, 0.25f + Fx.RANDOM.nextFloat() * 0.5f, 0});
			}
		} else if (!started) py = 0.45f + (float) Math.sin(Fx.time() * 3) * 0.02f;
		if (over) {
			dead += dt;
			vy += 1.9f * dt;
			py = Math.min(1.2f, py + vy * dt);
		}
		flapAnim = Math.max(0, flapAnim - dt * 4);
		int pw = Math.max(26, w / 14);
		float bx = 0.28f;
		int birdX = ox + Math.round(bx * w), birdY = oy + Math.round(py * h);
		for (float[] p : pillars) {
			if (started && !over) p[0] -= speed * dt;
			int px = ox + Math.round(p[0] * w);
			int gt = Math.round((p[1] - gap / 2) * h), gb = Math.round((p[1] + gap / 2) * h);
			column(g, px, oy, pw, gt, true);
			column(g, px, oy + gb, pw, h - gb, false);
			if (p[2] == 0 && p[0] * w + pw < bx * w) {
				p[2] = 1;
				score++;
				Fx.sound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1f + (score % 8) * 0.07f, 0.6f);
				fx.burst(birdX, birdY, 10, 0, 50, 2);
				fx.text(birdX, birdY - 14, "+1", 0);
			}
			if (!over && started) {
				boolean inX = birdX + 9 > px && birdX - 9 < px + pw;
				boolean inGap = birdY - 6 > oy + gt && birdY + 6 < oy + gb;
				if (inX && !inGap) die();
			}
		}
		pillars.removeIf(p -> p[0] < -0.2f);
		if (!over && started && (py > 1 || py < -0.05f)) die();
		phantom(g, birdX, birdY, Math.max(-0.6f, Math.min(1.2f, vy * 1.4f)));
		fx.draw(g, dt);
		Fx.text(g, String.valueOf(score), x + w / 2f, y + 16, 3f, 0xFFFFFFFF, 0, true);
		if (!started) {
			Fx.rainbowText(g, "FLAPPY PHANTOM", x + w / 2f, y + h * 0.25f, 2.6f, true);
			Fx.text(g, "Space or click to flap", x + w / 2f, y + h * 0.25f + 30, 1f, 0xFFFFFFFF, 0, true);
		}
		if (over && dead > 0.4f) {
			Fx.rainbowText(g, "GAME OVER", x + w / 2f, y + h * 0.35f, 2.6f, true);
			Fx.text(g, "Score " + score + (newBest ? "  ·  NEW BEST!" : ""), x + w / 2f, y + h * 0.35f + 30, 1.2f, newBest ? Fx.rgb(0.2f) : 0xFFFFFFFF, 0, true);
			Fx.text(g, "Space to fly again", x + w / 2f, y + h * 0.35f + 46, 1f, 0xFFB0B0C0, 0, true);
		}
	}

	private void die() {
		over = true;
		vy = -0.3f;
		shake.kick(10);
		Fx.sound(SoundEvents.PHANTOM_DEATH, 1f, 0.7f);
		newBest = ArcadeData.score("flappy", score);
	}

	/** A pillar of crying obsidian with an end stone cap at the gap. */
	private void column(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean top) {
		if (h <= 0) return;
		int t = 16;
		g.enableScissor(x, y, x + w, y + h);
		for (int yy = 0; yy < h; yy += t)
			for (int xx = 0; xx < w; xx += t)
				g.blit(RenderPipelines.GUI_TEXTURED, OBSIDIAN, x + xx, y + (top ? h - yy - t : yy), 0f, 0f, t, t, 16, 16);
		g.disableScissor();
		int cy = top ? y + h - 8 : y;
		g.enableScissor(x - 3, cy, x + w + 3, cy + 8);
		for (int xx = -3; xx < w + 3; xx += 8) g.blit(RenderPipelines.GUI_TEXTURED, STONE, x + xx, cy, 0f, 0f, 8, 8, 16, 16);
		g.disableScissor();
		Draw.rect(g, x, y, 2, h, 0x30FFFFFF);
	}

	/** The phantom: a long dark-blue body, flapping wings and glowing green eyes, tilted with its speed. */
	private void phantom(GuiGraphicsExtractor g, int cx, int cy, float tilt) {
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(cx, cy);
		pose.rotate(tilt * 0.6f);
		float wing = (float) Math.sin(Fx.time() * (started ? 14 : 7)) * (0.6f + flapAnim);
		// back wing
		wingPart(g, -2, -3, wing * 0.8f, 0xFF2A3C6A);
		Draw.rect(g, -12, -4, 22, 8, 0xFF3A5490);
		Draw.rect(g, -12, -4, 22, 2, 0xFF5470B0);
		Draw.rect(g, -16, -2, 5, 4, 0xFF2E4478);
		Draw.rect(g, -20, -1, 4, 2, 0xFF22345E);
		Draw.rect(g, 8, -5, 8, 9, 0xFF3A5490);
		Draw.rect(g, 12, -3, 3, 2, 0xFF7CFF5A);
		Draw.rect(g, 12, -3, 1, 1, 0xFFE8FFD8);
		wingPart(g, 0, -2, wing, 0xFF4A66A8);
		pose.popMatrix();
	}

	private void wingPart(GuiGraphicsExtractor g, int x, int y, float a, int color) {
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.rotate(-0.4f + a * 0.7f);
		Draw.rect(g, -6, -14, 10, 14, color);
		Draw.rect(g, -4, -20, 6, 6, color);
		Draw.rect(g, -6, -14, 10, 2, 0x30FFFFFF);
		pose.popMatrix();
	}

	@Override
	public boolean key(int key) {
		if (key == 32 || key == 265 || key == 87) {
			flap();
			return true;
		}
		return false;
	}

	@Override
	public boolean click(double mx, double my, int button) {
		flap();
		return true;
	}
}
