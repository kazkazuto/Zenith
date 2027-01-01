package dev.zenith.feature.rune;

import dev.zenith.profile.ItemData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * The runes on bows: a trail behind your own arrows. The server doesn't always say whose an arrow is, so one without an
 * owner is yours when it starts at your bow, the way you aimed, just after you shot. Adapted from Eclipse, with its
 * developer's permission.
 */
final class BowRunes {
	static final float SCALE = 0.78f;
	static final int LIFE = 16;
	private static final int MOST = 24, MOST_SHOTS = 12, ARRIVES = 14, WAIT = 6;
	private static final Set<String> SHORTBOWS = Set.of("terminator", "juju_shortbow", "artisanal_shortbow", "dragon_shortbow", "spirit_bow", "item_spirit_bow", "machine_gun_bow", "golden_gun");

	/** Made on first use: items can't be made yet while the game starts. */
	private static final class Things {
		static final ItemStack[] GOLD = {new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.GOLDEN_CARROT), new ItemStack(Items.GOLDEN_APPLE), new ItemStack(Items.GOLD_BLOCK), new ItemStack(Items.GOLD_NUGGET)};
		static final ItemParticleOption SLIME = new ItemParticleOption(ParticleTypes.ITEM, Items.SLIME_BALL);
	}

	interface Sink {
		void particle(ParticleOptions options, Vec3 at, Vec3 velocity, int tint);

		void item(ItemStack item, Vec3 at, Vec3 velocity);

		default void particle(ParticleOptions options, Vec3 at, Vec3 velocity) {
			particle(options, at, velocity, 0);
		}
	}

	private record Pending(AbstractArrow arrow, Vec3 from, Vec3 velocity, int born) {
	}

	private static final class Trail {
		final AbstractArrow arrow;
		final Shot shot;
		final int born;
		Vec3 before;
		int step, drawn = -1;

		Trail(AbstractArrow arrow, Shot shot, Vec3 before, int born) {
			this.arrow = arrow;
			this.shot = shot;
			this.before = before;
			this.born = born;
		}
	}

	private static final class Shot {
		final ClientLevel level;
		final LocalPlayer by;
		final int tick;
		final Vec3 eyes, aim;
		final Rune rune;
		/** Whether an arrow without an owner may be this one's. */
		final boolean loose;
		int packetTick = -1, packets, step;
		Vec3 packetAt;

		Shot(ClientLevel level, LocalPlayer by, Rune rune, boolean loose) {
			this.level = level;
			this.by = by;
			tick = by.tickCount;
			eyes = by.getEyePosition();
			aim = by.getLookAngle();
			this.rune = rune;
			this.loose = loose;
		}

		double along(Vec3 at) {
			return at.subtract(eyes).dot(aim);
		}

		double asideSqr(Vec3 at) {
			Vec3 delta = at.subtract(eyes);
			return delta.subtract(aim.scale(delta.dot(aim))).lengthSqr();
		}

		boolean starts(Vec3 at) {
			return along(at) >= -0.55 && along(at) <= 4.5 && asideSqr(at) <= 0.95 * 0.95;
		}

		boolean passes(Vec3 at) {
			double far = along(at), wide = 0.72 + Math.clamp(far * 0.13, 0, 2.6);
			return far >= 0.2 && far <= 48 && asideSqr(at) <= wide * wide;
		}

		/** Someone else is in the same spot looking the same way: it could be theirs. */
		boolean crowded() {
			return level.players().stream().anyMatch(p -> p != by && p.getEyePosition().distanceToSqr(eyes) < 1 && p.getLookAngle().dot(aim) > 0.75);
		}
	}

	private final RuneModels models;
	private final List<Shot> shots = new ArrayList<>();
	private final List<Pending> pending = new ArrayList<>();
	private final List<Trail> trails = new ArrayList<>();
	private ItemStack drawn = ItemStack.EMPTY;
	private int drawnFor, number;

	BowRunes(RuneModels models) {
		this.models = models;
	}

	void clear() {
		shots.clear();
		pending.clear();
		trails.clear();
		drawn = ItemStack.EMPTY;
	}

	/** A bow that shoots on a click instead of being drawn. */
	static boolean shortbow(ItemStack stack) {
		if (!stack.is(Items.BOW)) return false;
		if (SHORTBOWS.contains(ItemData.stampedId(stack).toLowerCase(Locale.ROOT))) return true;
		var lore = stack.get(DataComponents.LORE);
		return lore != null && lore.lines().stream().anyMatch(l -> l.getString().contains("Shortbow"));
	}

	private void shot(Minecraft mc, ItemStack bow, boolean loose) {
		Rune rune = Runes.on(bow);
		if (rune == null || rune.on != Rune.On.BOW) return;
		if (shots.size() >= MOST_SHOTS) shots.removeFirst();
		shots.add(new Shot(mc.level, mc.player, rune, loose));
	}

	/** An arrow came into view. */
	void loaded(Entity entity, ClientLevel level) {
		if (shots.isEmpty() || !(entity instanceof AbstractArrow arrow)) return;
		Shot last = shots.getLast();
		if (last.level != level || last.by.tickCount - last.tick > ARRIVES || arrow.getOwner() != null && arrow.getOwner() != last.by) return;
		if (pending.size() >= MOST) pending.removeFirst();
		pending.add(new Pending(arrow, arrow.position(), arrow.getDeltaMovement(), last.by.tickCount));
	}

	void tick(Minecraft mc, int stride) {
		LocalPlayer me = mc.player;
		int now = me.tickCount;
		shots.removeIf(s -> now - s.tick > 20);
		ItemStack held = me.getMainHandItem();
		if (mc.screen == null && (mc.options.keyUse.isDown() || mc.options.keyAttack.isDown()) && shortbow(held)) {
			if (shots.isEmpty() || now - shots.getLast().tick >= 2) shot(mc, held, true);
		} else if (me.isUsingItem() && me.getUseItem().is(Items.BOW)) {
			drawn = me.getUseItem();
			drawnFor++;
		} else {
			if (!drawn.isEmpty() && drawnFor >= 2) shot(mc, drawn, false);
			drawn = ItemStack.EMPTY;
			drawnFor = 0;
		}
		claim(me, now);
		if (trails.isEmpty()) return;
		Vec3 eyes = me.getEyePosition();
		Sink sink = sink(mc);
		for (Iterator<Trail> each = trails.iterator(); each.hasNext(); ) {
			Trail t = each.next();
			Vec3 at = t.arrow.position(), moved = at.subtract(t.before);
			if (t.arrow.getOwner() != null && t.arrow.getOwner() != me || now - t.born > 100 || moved.lengthSqr() > 100 || at.distanceToSqr(me.position()) > 64 * 64) {
				each.remove();
				continue;
			}
			if (t.arrow.isRemoved() || t.arrow.isInGround()) {
				// It hit something before it was seen to move: show at least one.
				if (t.drawn < 0 && at.distanceToSqr(t.shot.eyes) <= 16) draw(t.shot.rune, visible(at, eyes, t.shot.aim), t.shot.aim, t.step++, sink);
				each.remove();
				continue;
			}
			if (moved.lengthSqr() > 0.0025) {
				Vec3 way = moved.normalize();
				int points = Math.clamp((int) Math.ceil(moved.length() / 0.55), 1, 5);
				for (int i = 1; i <= points; i++) {
					int step = t.step++;
					Vec3 point = t.before.lerp(at, i / (double) points);
					if (step % stride != 0 || point.distanceToSqr(eyes) <= 0.7225) continue;
					draw(t.shot.rune, point, way, step, sink);
					t.drawn = now;
				}
			}
			t.before = at;
		}
	}

	/** Gives the arrows that came to the shots they're from. */
	private void claim(LocalPlayer me, int now) {
		for (Iterator<Pending> each = pending.iterator(); each.hasNext(); ) {
			Pending p = each.next();
			boolean mine = p.arrow.getOwner() == me;
			int waited = now - p.born;
			if (p.arrow.getOwner() != null && !mine) {
				each.remove();
			} else if (mine || p.arrow.isRemoved() || waited >= 2) {
				Shot from = from(p, mine);
				if (from != null) {
					if (trails.size() >= MOST) trails.removeFirst();
					trails.add(new Trail(p.arrow, from, p.from, now));
					each.remove();
				} else if (p.arrow.isRemoved() || waited >= WAIT) each.remove();
			}
		}
	}

	private Shot from(Pending p, boolean mine) {
		Vec3 velocity = p.velocity;
		if (velocity.lengthSqr() < 0.09) velocity = p.arrow.position().subtract(p.from);
		if (velocity.lengthSqr() < 0.09) velocity = p.arrow.getDeltaMovement();
		boolean moving = velocity.lengthSqr() >= 0.09;
		Vec3 way = moving ? velocity.normalize() : Vec3.ZERO;
		Shot latest = null, best = null;
		double least = Double.MAX_VALUE;
		for (Shot s : shots.reversed()) {
			int late = p.born - s.tick;
			if (late < 0 || late > ARRIVES) continue;
			if (mine && latest == null) latest = s;
			double straight = way.dot(s.aim);
			if (!moving || straight < 0.91 || !s.starts(p.from) || !mine && (!s.loose || s.crowded())) continue;
			double score = s.asideSqr(p.from) + (1 - straight) * 2 + late * 0.025;
			if (score < least) {
				least = score;
				best = s;
			}
		}
		return best == null ? latest : best;
	}

	private Sink sink(Minecraft mc) {
		return new Sink() {
			@Override
			public void particle(ParticleOptions options, Vec3 at, Vec3 velocity, int tint) {
				Runes.keep(RuneSprite.spawn(mc, UnaryOperator.identity(), at, velocity, RuneLook.of(options, SCALE, tint, false), number++, LIFE, Runes.size(), false));
			}

			@Override
			public void item(ItemStack item, Vec3 at, Vec3 velocity) {
				models.item(mc, item, at, velocity);
			}
		};
	}

	/** The server draws gold behind some bows' arrows; with a rune on, that is drawn in its place. */
	boolean replaces(Minecraft mc, ParticleOptions options, Vec3 at) {
		if (trails.isEmpty() && shots.isEmpty() || !gold(options)) return false;
		LocalPlayer me = mc.player;
		int now = me.tickCount;
		for (Trail t : trails) {
			if (t.shot.rune == Rune.GOLDEN || t.arrow.isRemoved() || awaySqr(at, t.before, t.arrow.position()) > 2.25) continue;
			if (t.drawn < 0 || now - t.drawn >= 2 && at.distanceToSqr(me.getEyePosition()) <= 2.25) {
				draw(t.shot.rune, visible(at, me.getEyePosition(), t.shot.aim), t.shot.aim, t.step++, sink(mc));
				t.drawn = now;
			}
			return true;
		}
		Shot from = null;
		double least = Double.MAX_VALUE;
		for (Shot s : shots.reversed()) {
			int age = now - s.tick;
			if (s.level != mc.level || s.by != me || !s.loose || age < 0 || age > ARRIVES || !s.passes(at) || s.crowded()) continue;
			double score = s.asideSqr(at) + age * 0.025;
			if (score < least) {
				least = score;
				from = s;
			}
		}
		if (from == null || from.rune == Rune.GOLDEN) return false;
		if (from.packetTick != now) {
			from.packetTick = now;
			from.packets = 0;
			from.packetAt = null;
		}
		if (from.packets < 3 && (from.packetAt == null || at.distanceToSqr(from.packetAt) > 0.3)) {
			from.packetAt = at;
			from.packets++;
			draw(from.rune, visible(at, me.getEyePosition(), from.aim), from.aim, from.step++, sink(mc));
		}
		return true;
	}

	/** A spot right at your eyes, pushed out to where it doesn't cover your view. */
	private static Vec3 visible(Vec3 at, Vec3 eyes, Vec3 aim) {
		return at.distanceToSqr(eyes) < 0.81 ? eyes.add(aim.scale(0.9)) : at;
	}

	private static double awaySqr(Vec3 at, Vec3 from, Vec3 to) {
		Vec3 line = to.subtract(from);
		double length = line.lengthSqr();
		return length < 1e-5 ? at.distanceToSqr(from) : at.distanceToSqr(from.add(line.scale(Math.clamp(at.subtract(from).dot(line) / length, 0, 1))));
	}

	static boolean gold(ParticleOptions options) {
		return switch (options) {
			case ItemParticleOption item -> {
				Item i = item.getItem().item().value();
				yield i == Items.GOLD_INGOT || i == Items.GOLD_NUGGET || i == Items.GOLD_BLOCK || i == Items.GOLDEN_APPLE || i == Items.GOLDEN_CARROT;
			}
			case BlockParticleOption block -> block.getState().is(Blocks.GOLD_BLOCK);
			case DustParticleOptions dust -> gold(dust.getColor());
			case DustColorTransitionOptions dust -> gold(dust.getFromColor()) || gold(dust.getToColor());
			case ColorParticleOption c -> gold(new Vector3f(c.getRed(), c.getGreen(), c.getBlue()));
			default -> false;
		};
	}

	private static boolean gold(Vector3f c) {
		return c.x >= 0.75f && c.y >= 0.43f && c.x >= c.y && c.z <= 0.35f && c.y - c.z >= 0.32f;
	}

	/** One step of a trail. */
	static void draw(Rune rune, Vec3 at, Vec3 way, int step, Sink sink) {
		Vec3 side = way.cross(new Vec3(0, 1, 0)).normalize();
		if (side.lengthSqr() < 0.01) side = new Vec3(1, 0, 0);
		Vec3 up = side.cross(way), drift = way.scale(-0.04);
		Vec3 around = side.scale(Math.cos(step * 0.56)).add(up.scale(Math.sin(step * 0.56)));
		switch (rune) {
			case LAVA -> sink.particle(ParticleTypes.FALLING_LAVA, at, drift);
			case GEM -> sink.particle(ParticleTypes.HAPPY_VILLAGER, at.add(around.scale(0.075)), drift, -8984740);
			case SLIMY -> sink.particle(Things.SLIME, at.add(around.scale(0.07)), around.scale(0.027));
			case WHITE_SPIRAL -> sink.particle(ParticleTypes.FIREWORK, at.add(around.scale(0.19)), drift, -656385);
			case SMOKEY -> sink.particle(ParticleTypes.SMOKE, at.add(around.scale(0.055)), drift.add(0, 0.013, 0));
			case MAGICAL -> sink.particle(ParticleTypes.WITCH, at.add(around.scale(0.11)), drift, -4365334);
			case FIRE_SPIRAL -> sink.particle(ParticleTypes.FLAME, at.add(around.scale(0.16)), drift);
			case GOLDEN -> {
				sink.particle(ParticleTypes.SMOKE, at, drift, 16768823);
				if (step % 4 == 0) sink.item(Things.GOLD[step / 4 % Things.GOLD.length], at, around.scale(0.04).add(drift));
			}
			case WAKE -> sink.particle(ParticleTypes.FALLING_WATER, at.add(around.scale(0.12)), around.scale(0.047));
			case BITE -> {
				sink.particle(ParticleTypes.HAPPY_VILLAGER, at.add(side.scale(0.15)), drift);
				sink.particle(ParticleTypes.FALLING_LAVA, at.add(side.scale(-0.15)), drift);
			}
			case END -> {
				sink.particle(ParticleTypes.SMOKE, at, drift, 2368554);
				sink.particle(ParticleTypes.WITCH, at.add(around.scale(0.17)), drift, -5286196);
			}
			case ICE -> sink.particle(ParticleTypes.WHITE_SMOKE, at.add(around.scale(0.12)), around.scale(0.031), -1837825);
			default -> {
			}
		}
	}
}
