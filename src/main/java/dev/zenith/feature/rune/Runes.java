package dev.zenith.feature.rune;

import dev.zenith.core.DragSimOnly;
import dev.zenith.feature.custom.ItemCustomizer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/** Draws the runes you picked for your gear, around you and only on your screen. The armor's loop is adapted from Eclipse, with its developer's permission. */
public final class Runes {
	private static final EquipmentSlot[] WORN = {EquipmentSlot.FEET, EquipmentSlot.CHEST, EquipmentSlot.HEAD};
	/** The most particles for one piece of armor, and for bows and weapons together. */
	private static final int MOST = 192, MOST_LOOSE = 480;
	/** Nothing is drawn closer to your eyes than this. */
	private static final double CLEAR = 0.7;

	private static final class Active {
		final Rune rune;
		final boolean groundOnly;
		final List<Particle> particles = new ArrayList<>();
		int next, step, turn;

		Active(Rune rune, boolean groundOnly) {
			this.rune = rune;
			this.groundOnly = groundOnly;
		}
	}

	private static final Map<EquipmentSlot, Active> ACTIVE = new EnumMap<>(EquipmentSlot.class);
	private static final Deque<Particle> LOOSE = new ArrayDeque<>();
	private static final RuneModels MODELS = new RuneModels();
	private static final BowRunes BOWS = new BowRunes(MODELS);
	private static LocalPlayer player;
	private static ClientLevel level;
	private static Vec3 before;

	private Runes() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(Runes::tick);
		ClientEntityEvents.ENTITY_LOAD.register(BOWS::loaded);
		LevelRenderEvents.COLLECT_SUBMITS.register(MODELS::draw);
	}

	static BowRunes bows() {
		return BOWS;
	}

	/** The server's own trail on an arrow of yours that has a rune; true when it's to be left out. */
	public static boolean replaces(net.minecraft.core.particles.ParticleOptions options, Vec3 at) {
		return showing() && BOWS.replaces(Minecraft.getInstance(), options, at);
	}

	/** Whether particles are to be drawn at all. */
	static boolean showing() {
		Minecraft mc = Minecraft.getInstance();
		return mc.player != null && mc.level != null && !DragSimOnly.hidden() && mc.options.particles().get() != ParticleStatus.MINIMAL && !mc.player.isSpectator() && !mc.player.isSleeping();
	}

	static Rune on(ItemStack stack) {
		return ItemCustomizer.rune(stack);
	}

	/** Whether the game is set to fewer particles. */
	static boolean fewer() {
		return Minecraft.getInstance().options.particles().get() == ParticleStatus.DECREASED;
	}

	static float size() {
		return ItemCustomizer.runeScale();
	}

	/** Counts a bow's or weapon's particle; the oldest makes room. */
	static void keep(Particle particle) {
		if (particle == null) return;
		if (LOOSE.size() >= MOST_LOOSE) LOOSE.removeFirst().remove();
		LOOSE.add(particle);
	}

	private static void tick(Minecraft mc) {
		if (!showing()) {
			clear();
			return;
		}
		LocalPlayer me = mc.player;
		if (player != me || level != mc.level || before == null || before.distanceToSqr(me.position()) > 16) {
			// Somewhere else all at once: nothing trails behind.
			clear();
			player = me;
			level = mc.level;
			before = me.position();
			return;
		}
		Vec3 travel = me.position().subtract(before);
		before = me.position();
		boolean moving = travel.horizontalDistanceSqr() >= 6.25e-4;
		LOOSE.removeIf(p -> !p.isAlive());
		MODELS.tick();
		int stride = fewer() ? 2 : 1;
		RuneFrames frames = null;
		for (EquipmentSlot slot : WORN) {
			Rune rune = on(me.getItemBySlot(slot));
			boolean first = mc.options.getCameraType().isFirstPerson();
			if (rune == null || first && ItemCustomizer.runesAway()) {
				clear(slot);
				continue;
			}
			boolean groundOnly = rune == Rune.GRAND_GARDENING && first;
			Active active = ACTIVE.get(slot);
			if (active == null || active.rune != rune || active.groundOnly != groundOnly) {
				clear(slot);
				ACTIVE.put(slot, active = new Active(rune, groundOnly));
			}
			active.particles.removeIf(p -> !p.isAlive());
			int period = ArmorRunes.period(rune, moving) * stride;
			if (period == 0 || rune == Rune.FLOWING_FALL && !me.onGround() || mc.screen != null || me.tickCount < active.next) continue;
			boolean even = ArmorRunes.even(rune);
			int turn = even ? active.turn % period : 0, of = even ? period : 1;
			active.turn = turn + 1;
			active.next = me.tickCount + (even ? 1 : period);
			if (frames == null) frames = RuneFrames.of(mc, me);
			RuneFrames here = moving && slot == EquipmentSlot.FEET ? frames.along(travel) : frames;
			List<Particle> live = active.particles;
			int step = active.step;
			if (turn + 1 >= of) active.step += stride;
			int[] picture = {step};
			Vec3 eye = first ? me.getEyePosition() : null;
			double clear = groundOnly ? 1 : CLEAR;
			float size = groundOnly ? Math.min(size(), 1.25f) : size();
			boolean spellbound = rune == Rune.SPELLBOUND;
			ArmorRunes.emit(rune, ArmorRunes.Emitter.shared((options, at, velocity, scale, life, tint) -> {
				if (live.size() >= MOST || eye != null && eye.distanceToSqr(at) < clear * clear) return;
				Particle p = RuneSprite.spawn(mc, UnaryOperator.identity(), at, velocity, RuneLook.of(options, scale, tint, spellbound), picture[0]++, RuneLook.life(life), size, spellbound);
				if (p != null) live.add(p);
			}, (flower, at, wide, yaw, life) -> MODELS.flower(mc, rune, flower, at, wide, yaw, life), here, ArmorRunes.anchor(rune, here), step, turn, of, stride, moving, groundOnly));
		}
		BOWS.tick(mc, stride);
	}

	private static void clear(EquipmentSlot slot) {
		Active active = ACTIVE.remove(slot);
		if (active == null) return;
		active.particles.forEach(Particle::remove);
		MODELS.clear(active.rune);
	}

	private static void clear() {
		if (player == null && ACTIVE.isEmpty() && LOOSE.isEmpty()) return;
		ACTIVE.values().forEach(a -> a.particles.forEach(Particle::remove));
		ACTIVE.clear();
		LOOSE.forEach(Particle::remove);
		LOOSE.clear();
		MODELS.clear();
		BOWS.clear();
		player = null;
		level = null;
		before = null;
	}

	/** How many particles are out now, for the tests: a slot's, or the bows' and weapons'. */
	public static int count(EquipmentSlot slot) {
		if (slot == null) return LOOSE.size();
		Active a = ACTIVE.get(slot);
		return a == null ? 0 : a.particles.size();
	}

	public static int models() {
		return MODELS.count();
	}
}
