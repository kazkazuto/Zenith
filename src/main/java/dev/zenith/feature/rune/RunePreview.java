package dev.zenith.feature.rune;

import dev.zenith.feature.custom.ItemCustomizer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * A rune played on a menu, around a figure drawn there: the same shapes as in the world, flattened. What is behind the
 * figure is drawn before it and the rest after. Adapted from Eclipse, with its developer's permission.
 */
public final class RunePreview {
	private static final int MOST = 192;
	/** How fast the figure "walks" for a trail, in blocks a tick. */
	private static final double WALK = 0.066;
	private static final Matrix4f FRONT = new Matrix4f().scale(1, -1, -1);

	private record Bit(RuneLook look, Identifier flower, ItemStack item, Vec3 from, Vec3 velocity, float size, float yaw, int born, int life, int number) {
	}

	private final List<Bit> bits = new ArrayList<>();
	private Rune rune;
	private int tick, next, step, turn;
	private long started;
	private float elapsed;

	/** Moves it on to now; once each frame, before the two passes. */
	public void advance(Rune now) {
		long ms = Util.getMillis();
		if (rune != now) {
			bits.clear();
			rune = now;
			tick = next = step = turn = 0;
			started = ms;
		}
		if (rune == null) return;
		elapsed = (ms - started) / 50f;
		int current = (int) elapsed;
		// Left alone for a while: only its last moments matter.
		if (current - tick > 45) {
			bits.clear();
			tick = current - 45;
		}
		for (; tick <= current; tick++) {
			bits.removeIf(b -> tick - b.born >= b.life);
			if (tick >= next) emit();
		}
	}

	private static RuneFrames.Frame frame(double x, double y) {
		return new RuneFrames.Frame(new Vec3(x, y, 0), FRONT);
	}

	private void emit() {
		boolean moving = rune.on == Rune.On.BOOTS;
		int stride = Runes.fewer() ? 2 : 1;
		int[] picture = {step};
		ArmorRunes.ParticleSink sink = (options, at, velocity, scale, life, tint) -> particle(options, at, velocity, scale, life, tint, picture[0]++);
		switch (rune.on) {
			case WEAPON -> {
				next = tick + 24;
				KillRunes.draw(rune, step++, stride, (options, at, velocity, scale, life, tint) -> sink.spawn(options, at.add(0, 1, 0), velocity, scale, life, tint));
			}
			case BOW -> {
				next = tick + stride;
				int at = step++ % 30;
				if (at >= 24) return;
				Vec3 way = new Vec3(0.98, 0.2, 0).normalize();
				BowRunes.draw(rune, new Vec3(-1.15, 0.8, 0).add(way.scale(0.1 * at)), way, at, new BowRunes.Sink() {
					@Override
					public void particle(ParticleOptions options, Vec3 from, Vec3 velocity, int tint) {
						RunePreview.this.particle(options, from, velocity, BowRunes.SCALE, BowRunes.LIFE, tint, step + bits.size());
					}

					@Override
					public void item(ItemStack item, Vec3 from, Vec3 velocity) {
						add(new Bit(null, null, item, from, velocity, 0.22f, 0, tick, RuneModels.FALL, step));
					}
				});
			}
			default -> {
				int period = Math.max(1, ArmorRunes.period(rune, moving)) * stride, of = ArmorRunes.even(rune) ? period : 1;
				turn %= of;
				next = tick + period / of;
				double x = moving ? tick * WALK : 0;
				RuneFrames frames = new RuneFrames(frame(x, 1.75), frame(x, 1.14), frame(x, 0.47), frame(x, 0.1), frame(x - 0.13, 0.1), frame(x + 0.13, 0.1), frame(x, 0));
				if (moving) frames = frames.along(new Vec3(1, 0, 0));
				ArmorRunes.emit(rune, ArmorRunes.Emitter.shared(sink, (flower, at, wide, yaw, life) -> add(new Bit(null, RuneLook.block(flower.getBlock()), null, at, Vec3.ZERO, wide, yaw, tick, life, step)),
						frames, ArmorRunes.anchor(rune, frames), step, turn, of, stride, moving, false));
				if (++turn >= of) step += stride;
			}
		}
	}

	private void particle(ParticleOptions options, Vec3 at, Vec3 velocity, float scale, int life, int tint, int number) {
		RuneLook look = RuneLook.of(options, scale, tint, rune == Rune.SPELLBOUND);
		add(new Bit(look, null, null, at, velocity, look.width(), 0, tick, RuneLook.life(life), number));
	}

	private void add(Bit bit) {
		if (bits.size() < MOST) bits.add(bit);
	}

	/**
	 * Draws the half behind the figure, or the half in front of it.
	 *
	 * @param x    the middle of the figure's feet
	 * @param unit how many pixels a block is
	 * @param yaw  how far the figure is turned, in degrees; what is on it turns along
	 */
	public void draw(GuiGraphicsExtractor g, float x, float y, float unit, float yaw, boolean front) {
		if (rune == null) return;
		boolean trail = rune.on == Rune.On.BOOTS, turns = !trail && rune.on != Rune.On.BOW && rune.on != Rune.On.WEAPON, spellbound = rune == Rune.SPELLBOUND;
		double walked = trail ? elapsed * WALK : 0, cos = Math.cos(Math.toRadians(yaw)), sin = Math.sin(Math.toRadians(yaw));
		float big = rune == Rune.GRAND_GARDENING ? Math.min(ItemCustomizer.runeScale(), 1.25f) : ItemCustomizer.runeScale();
		var pose = g.pose();
		for (Bit b : bits) {
			double age = Math.max(0, elapsed - b.born), progress = Math.min(1, age / b.life);
			boolean flower = b.flower != null, floats = rune.on == Rune.On.CHESTPLATE;
			Vec3 at = b.from.add(b.item != null ? RuneModels.fallen(b.velocity, age) : flower ? new Vec3(0, RuneModels.rise(age, floats), 0) : b.look.moved(b.velocity, age, progress, spellbound));
			// What falls goes into the ground there, as it does in the world.
			if (trail && !flower && at.y < -0.05) continue;
			double px = at.x - walked, pz = at.z;
			if (turns) {
				double t = px * cos + pz * sin;
				pz = pz * cos - px * sin;
				px = t;
			}
			if (pz >= 0 != front) continue;
			float size = b.size * unit * (b.item != null ? RuneModels.fade(age) : flower ? RuneModels.grown(age, b.life) : big);
			if (size < 0.5f) continue;
			// What's nearer stands a little lower, as if seen from slightly above.
			float sx = (float) (x + px * unit), sy = (float) (y - (at.y - pz * 0.16) * unit);
			if (flower) sy -= size / 2;
			pose.pushMatrix();
			pose.translate(sx, sy);
			if (b.item != null) {
				pose.rotate((float) Math.toRadians(14 * age));
				pose.scale(size / 16, size / 16);
				g.fakeItem(b.item, -8, -8);
			} else {
				float wide = 1;
				if (flower) {
					double turn = Math.toRadians(RuneModels.turn(b.yaw, age, floats));
					wide = (float) Math.max(Math.abs(Math.cos(turn)), Math.abs(Math.sin(turn)));
				}
				pose.scale(size / 16 * wide, size / 16);
				boolean chip = !flower && b.look.chip();
				int argb = flower ? 0xFFFFFFFF : Math.round(255 * RuneLook.alpha(progress)) << 24 | b.look.rgb() & 0xFFFFFF;
				Identifier texture = flower ? b.flower : b.look.texture(progress, b.number);
				if (chip) g.blit(RenderPipelines.GUI_TEXTURED, texture, -8, -8, RuneLook.chipX(b.number), RuneLook.chipY(b.number), 16, 16, RuneLook.CHIP, RuneLook.CHIP, 16, 16, argb);
				else g.blit(RenderPipelines.GUI_TEXTURED, texture, -8, -8, 0, 0, 16, 16, 16, 16, 16, 16, argb);
			}
			pose.popMatrix();
		}
	}
}
