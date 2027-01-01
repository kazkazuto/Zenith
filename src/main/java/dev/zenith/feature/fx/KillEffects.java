package dev.zenith.feature.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.zenith.Config;
import dev.zenith.channel.ZenithChannel;
import dev.zenith.core.Category;
import dev.zenith.core.DragSimOnly;
import dev.zenith.core.Entities;
import dev.zenith.core.Feature;
import dev.zenith.feature.price.DropTable;
import dev.zenith.feature.rune.KillRunes;
import dev.zenith.setting.ActionSetting;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.IntSetting;
import dev.zenith.testmode.TestMode;
import dev.zenith.ui.KillEffectsScreen;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Util;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * An effect where a mob dies by your hand. Whose kill it was comes from the server: its own line for each of your kills,
 * or a boss's summary with your damage on it. The place is matched up here with a mob that just died near you.
 */
public final class KillEffects extends Feature {
	/** Which look a kill gets. {@code size} is how big the effect is next to one on a player-sized mob. */
	public enum Kind {
		SLAYER("Slayer bosses", "lightning", 1.25), DRAGON("Dragons", "fireworks", 3.2), MINI("Mini bosses", "shatter", 1.15), MOB("Normal mobs", "petals", 1);

		public final String label, first;
		final double size;

		Kind(String label, String first, double size) {
			this.label = label;
			this.first = first;
			this.size = size;
		}
	}

	private static final Set<String> SLAYERS = Set.of("revenant horror", "atoned horror", "voidgloom seraph", "riftborn seraph", "voidbound dragon", "umbral wyrmling", "dreadfang drake",
			"abyssal harbinger", "endermauler", "voidbound i", "voidbound ii", "voidbound iii");
	/** The slayers' own mini bosses, and everything else that's more than a mob and less than a dragon. */
	private static final Set<String> MINIS = Set.of("endstone protector", "warden", "the disturbed", "disturbed", "special zealot", "golden ghoul", "revenant sycophant", "revenant champion", "deformed revenant",
			"corrupted revenant", "atoned champion", "atoned revenant", "voidling devotee", "voidling radical", "voidcrazed maniac", "duskfang stalker", "voidscale reaper", "abyssborn devourer",
			"abyssal reflection", "wraith harbinger", "lost adventurer", "frozen adventurer", "angry archaeologist", "shadow assassin", "king midas");

	/** How long after a mob falls its kill can still be told, and how long a kill waits for its mob to fall, in milliseconds. */
	private static final long FALLEN = 1_500, BOSS_FALLEN = 12_000, WAIT = 700, BOSS_WAIT = 2_500;
	private static final double NEAR = 64, FAR = 160;

	/** A boss's tier at the end of its name. */
	private static final String TIER = " (?:[iv]+|\\d+)$";

	private static KillEffects it;

	private final BoolSetting lighter = add(new BoolSetting("lighter", "Lighter for normal mobs", "Fewer pieces and a shorter effect on normal mobs, for grinding.", true));
	private final IntSetting most = add(new IntSetting("most", "Most at once", "Past this, the oldest normal mob's effect makes room.", 12, 1, 30, ""));
	private final IntSetting volume = add(new IntSetting("volume", "Volume", "For all of them together. Each has its own volume too.", 60, 0, 100, "%").preview(KillEffects::hear));

	/** A mob seen dying, until a kill claims it. */
	private record Fallen(int id, Vec3 at, double tall, String name, boolean hit, long when) {
	}

	private record Kill(Kind kind, String name, long when) {
	}

	private static final class Playing {
		final Kind kind;
		final KillStyles.Style style;
		final Config.Fx fx;
		final Vec3 at;
		final double scale;
		long start = Util.getMillis();
		final int seed = ThreadLocalRandom.current().nextInt(100_000);
		final int opacity;

		Playing(Kind kind, KillStyles.Style style, Config.Fx fx, Vec3 at, double scale) {
			this.kind = kind;
			this.style = style;
			this.fx = fx;
			this.at = at;
			this.scale = scale;
			opacity = fx.opacity;
		}
	}

	private final List<Fallen> fallen = new ArrayList<>();
	private final Set<Integer> dying = new HashSet<>();
	private final Map<Integer, Long> hits = new HashMap<>();
	private final Deque<Kill> waiting = new ArrayDeque<>();
	private final List<Playing> playing = new ArrayList<>();
	private final Map<Kind, Long> told = new HashMap<>();
	private Object level;
	private String slayer = "";
	private long heard;

	public KillEffects() {
		super("killEffects", "Kill Effects", "An effect and a sound where a mob or boss dies, on your own kills. Only you see it.", Category.COSMETICS, false);
		it = this;
		add(new ActionSetting("open", "Choose effects", "Pick one for slayer bosses, dragons, mini bosses and normal mobs, with a live preview.", "Open", KillEffectsScreen::open));
	}

	public static boolean on() {
		return it != null && it.enabled() && !DragSimOnly.hidden();
	}

	/** Whether kills are followed: for an effect of these, or for the rune on the weapon in your hand. */
	private static boolean following() {
		return on() || it != null && !DragSimOnly.hidden() && KillRunes.wanted();
	}

	@Override
	public void init() {
		ZenithChannel.listen("slayer_boss", line -> slayer = line.text("mob"));
		ZenithChannel.listen("kill", line -> {
			if (!following()) return;
			String mob = line.text("mob"), name = line.text("name");
			killed(!slayer.isEmpty() && mob.equals(slayer) ? Kind.SLAYER : kind(mob, name), plain(name.isBlank() ? mob : name));
		});
		AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
			if (following() && world.isClientSide() && entity instanceof LivingEntity) hits.put(entity.getId(), Util.getMillis());
			return InteractionResult.PASS;
		});
		ClientEntityEvents.ENTITY_UNLOAD.register((entity, world) -> {
			// Some mobs are simply gone when they die, without falling over first.
			if (following() && world == level && entity.getRemovalReason() != Entity.RemovalReason.UNLOADED_TO_CHUNK) fell(entity);
		});
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
		LevelRenderEvents.COLLECT_SUBMITS.register(this::render);
	}

	/** A boss whose summary said you did damage; its kill line often came just before. */
	public static void boss(String name) {
		if (following()) it.killed(kind("", name), plain(name));
	}

	/** Your slayer boss is down, for when the server's own data is off. */
	public static void slain() {
		if (following()) it.killed(Kind.SLAYER, "");
	}

	/** Which look a mob gets, from the names the server gives it. */
	static Kind kind(String mob, String name) {
		if (DropTable.nihil(mob) || DropTable.nihil(name)) return Kind.SLAYER;
		for (String raw : new String[]{name, mob}) {
			String k = plain(raw).replaceFirst(TIER, "");
			if (k.isEmpty()) continue;
			if (SLAYERS.contains(k) || SLAYERS.contains(plain(raw))) return Kind.SLAYER;
			if (k.endsWith(" dragon") || k.equals("ender dragon")) return Kind.DRAGON;
			if (MINIS.contains(k)) return Kind.MINI;
		}
		return Kind.MOB;
	}

	/** "[Lv55] Zealot", "nest_zealot" and "Zealot" all the same. */
	static String plain(String name) {
		return name.replaceAll("§.", "").replaceFirst("(?i)^\\s*\\[lvl? ?\\d+]\\s*", "").replace('_', ' ').strip().toLowerCase(Locale.ROOT);
	}

	private static boolean nova(Kind kind) {
		return kind==Kind.SLAYER && dev.zenith.feature.price.Achievements.wearing(dev.zenith.feature.price.Achievements.Reward.NOVA);
	}
	private void killed(Kind kind, String name) {
		if (TestMode.running() || !KillRunes.wanted() && (!on() || !nova(kind) && Config.get().kill(kind).style.isEmpty())) return;
		long now = Util.getMillis();
		if (kind != Kind.MOB) {
			// A boss can be told twice, by its kill line and by its summary.
			Long last = told.get(kind);
			boolean summed = kind != Kind.MINI || name.equals("warden") || name.contains("protector") || name.contains("disturbed");
			if (summed && last != null && now - last < 4_500) {
				// The second telling may be the one with a name.
				if (!name.isEmpty() && waiting.removeIf(k -> k.kind == kind && k.name.isEmpty())) waiting.add(new Kill(kind, name, now));
				return;
			}
			if (summed) told.put(kind, now);
		}
		if (waiting.size() < 60) waiting.add(new Kill(kind, name, now));
	}

	private static boolean mob(Entity e) {
		// Some of the server's mobs wear a player's body; a real player's id is of version 4.
		return e instanceof LivingEntity && !(e instanceof ArmorStand) && (!(e instanceof Player p) || p != Minecraft.getInstance().player && p.getUUID().version() != 4);
	}

	private void fell(Entity e) {
		if (!mob(e) || dying.contains(e.getId())) return;
		var me = Minecraft.getInstance().player;
		if (me == null || e.distanceToSqr(me) > FAR * FAR) return;
		dying.add(e.getId());
		String name = name(e);
		if (fallen.size() >= 200) fallen.removeFirst();
		fallen.add(new Fallen(e.getId(), e.position(), e.getBbHeight(), name, hits.remove(e.getId()) != null, Util.getMillis()));
	}

	/** What the mob is called, by its own name or the tag floating over it, which the server can write backwards. */
	private static String name(Entity e) {
		StringBuilder out = new StringBuilder(Entities.name(e));
		for (Entity tag : e.level().getEntities(e, e.getBoundingBox().inflate(0.6, 1.6, 0.6)))
			if (!mob(tag) && !(tag instanceof Player)) out.append(' ').append(Entities.name(tag));
		return out.toString().toLowerCase(Locale.ROOT);
	}

	private void tick(Minecraft mc) {
		if (mc.level != level) {
			level = mc.level;
			clear();
		}
		if (!following() || mc.level == null || mc.player == null) {
			if (!fallen.isEmpty() || !waiting.isEmpty() || !dying.isEmpty() || !hits.isEmpty()) forget();
			return;
		}
		long now = Util.getMillis();
		for (Entity e : mc.level.entitiesForRendering())
			if (e instanceof LivingEntity body && (body.deathTime > 0 || body.isDeadOrDying()) && !dying.contains(e.getId())) fell(e);
		for (var each = waiting.iterator(); each.hasNext(); ) {
			Kill kill = each.next();
			Fallen found = match(kill, mc.player.getEyePosition(), mc.player.getViewVector(1), now);
			if (found != null) {
				fallen.remove(found);
				if (on()) play(kill.kind, found.at, scale(kill.kind, found.tall));
				KillRunes.died(found.at, found.tall);
				each.remove();
			} else if (now - kill.when > (kill.kind == Kind.MOB ? WAIT : BOSS_WAIT)) each.remove();
		}
		if (mc.level.getGameTime() % 40 == 0) {
			fallen.removeIf(f -> now - f.when > BOSS_FALLEN);
			hits.values().removeIf(at -> now - at > 60_000);
			if (dying.size() > 400) dying.removeIf(id -> mc.level.getEntity(id) == null && fallen.stream().noneMatch(f -> f.id == id));
		}
	}

	/** The likeliest of the mobs that just died: the right name first, then one you hit, the newest, the nearest and the most in view. */
	private Fallen match(Kill kill, Vec3 eye, Vec3 view, long now) {
		Fallen best = null;
		double least = Double.MAX_VALUE;
		boolean boss = kill.kind != Kind.MOB;
		for (Fallen f : fallen) {
			double away = f.at.distanceTo(eye);
			if (now - f.when > (boss ? BOSS_FALLEN : FALLEN) || away > (boss ? FAR : NEAR)) continue;
			boolean named = tagged(f.name, kill.name.replaceFirst(TIER, ""));
			// A dragon is known by its size; any other boss has to be the one, or the one you were hitting.
			boolean fits = named || (kill.kind == Kind.DRAGON ? f.tall > 4 : f.hit || kill.kind == Kind.SLAYER && SLAYERS.stream().anyMatch(s -> tagged(f.name, s)));
			if (boss && !fits) continue;
			double score = away + (named ? 0 : 60) + (f.hit ? 0 : 25) + (now - f.when) / 60.0 - view.dot(f.at.add(0, f.tall / 2, 0).subtract(eye).normalize()) * 8;
			if (score < least) {
				least = score;
				best = f;
			}
		}
		return best;
	}

	/** Whether a tag has this name on it, forwards or backwards. */
	private static boolean tagged(String tag, String name) {
		return !name.isEmpty() && (tag.contains(name) || tag.contains(new StringBuilder(name).reverse()));
	}

	/** A taller mob gets a taller effect, within reason. */
	static double scale(Kind kind, double tall) {
		return kind == Kind.DRAGON ? kind.size : kind.size * Math.clamp(tall / 1.95, 0.55, 1.7);
	}

	/** Plays what's chosen for a kind of kill at a spot. */
	public static void play(Kind kind, Vec3 at, double scale) {
		Config.KillLook look = Config.get().kill(kind);
		KillStyles.Style style = nova(kind) ? KillStyles.NOVA : look.style.equals(KillStyles.RANDOM) ? KillStyles.ALL.get(ThreadLocalRandom.current().nextInt(KillStyles.ALL.size())) : KillStyles.byId(look.style);
		if (style == null) return;
		Config.Fx fx = new Config.Fx();
		fx.copy(style==KillStyles.NOVA ? KillStyles.look(style) : look.style.equals(KillStyles.RANDOM) ? mixed(look, style) : look.fx);
		show(kind, style, fx, at, scale);
		long now = Util.getMillis();
		// A whole group dying at once makes one sound, not twenty.
		if (now - it.heard > 70) {
			it.heard = now;
			sound(look, style, kind == Kind.MOB ? 0.7f : 1f);
		}
	}

	/** Random keeps every style's own colors, at your size, speed and so on. */
	public static Config.Fx mixed(Config.KillLook look, KillStyles.Style style) {
		Config.Fx fx = new Config.Fx(), own = KillStyles.look(style);
		fx.copy(look.fx);
		fx.color = own.color;
		fx.color2 = own.color2;
		fx.rainbow = own.rainbow;
		fx.rainbow2 = own.rainbow2;
		return fx;
	}

	private static void show(Kind kind, KillStyles.Style style, Config.Fx fx, Vec3 at, double scale) {
		var list = it.playing;
		while (list.size() >= it.most.get()) {
			int drop = 0;
			for (int i = 0; i < list.size(); i++) if (list.get(i).kind == Kind.MOB) {
				drop = i;
				break;
			}
			if (kind == Kind.MOB && list.get(drop).kind != Kind.MOB) return;
			list.remove(drop);
		}
		boolean light = kind == Kind.MOB && it.lighter.on();
		if (light) {
			fx.sparkles = fx.sparkles * 55 / 100;
			fx.speed = fx.speed * 5 / 4;
		}
		list.add(new Playing(kind, style, fx, at, scale));
	}

	/** Shows one a few steps ahead of you. */
	public static void demo(Kind kind) {
		var mc = Minecraft.getInstance();
		if (mc.player == null) return;
		Vec3 ahead = Vec3.directionFromRotation(0, mc.player.getYRot()).scale(kind == Kind.DRAGON ? 9 : 4.5);
		play(kind, mc.player.position().add(ahead), kind.size);
	}

	/** The same, for one style as it comes. */
	public static void demo(KillStyles.Style style) {
		var mc = Minecraft.getInstance();
		if (mc.player == null) return;
		show(Kind.SLAYER, style, KillStyles.look(style), mc.player.position().add(Vec3.directionFromRotation(0, mc.player.getYRot()).scale(4.5)), 1);
		sound(new Config.KillLook(), style, 1);
	}

	/** For the tests: one already this many milliseconds in. */
	static void showAt(KillStyles.Style style, Vec3 at, double scale, long into) {
		var one = new Playing(Kind.SLAYER, style, KillStyles.look(style), at, scale);
		one.start -= into;
		it.playing.add(one);
	}

	/** Where the last one is playing, or null. */
	static Vec3 last() {
		return it.playing.isEmpty() ? null : it.playing.getLast().at;
	}

	static String lastKind() {
		return it.playing.isEmpty() ? "" : it.playing.getLast().kind.name();
	}

	public static int count() {
		return it.playing.size();
	}

	public static void clear() {
		it.playing.clear();
		it.told.clear();
		it.slayer = "";
		it.forget();
	}

	private void forget() {
		fallen.clear();
		waiting.clear();
		dying.clear();
		hits.clear();
	}

	// ------------------------------------------------------------------ sound

	/** The sounds to pick from: name, then the game's id. The first plays the one that suits the effect. */
	public static final String[][] SOUNDS = {{"Default", ""}, {"Silent", "-"}, {"Ding", "entity.experience_orb.pickup"}, {"Level up", "entity.player.levelup"}, {"Pling", "block.note_block.pling"},
			{"Bell", "block.note_block.bell"}, {"Chime", "block.amethyst_block.chime"}, {"Bass drop", "block.note_block.bass"}, {"Thunder", "entity.lightning_bolt.impact"}, {"Glass", "block.glass.break"},
			{"Firework", "entity.firework_rocket.blast"}, {"Totem", "item.totem.use"}, {"Anvil", "block.anvil.land"}, {"Pop", "entity.item.pickup"}, {"Meow", "entity.cat.ambient"}};

	public static int soundIndex(String id) {
		for (int i = 0; i < SOUNDS.length; i++) if (SOUNDS[i][1].equals(id)) return i;
		return 0;
	}

	public static void sound(Config.KillLook look, KillStyles.Style style, float by) {
		float loud = look.volume / 100f * it.volume.get() / 100f * by;
		if (loud <= 0 || look.sound.equals("-") || style == null) return;
		boolean own = look.sound.isEmpty();
		float pitch = (own ? style.pitch() : 1) * (0.95f + ThreadLocalRandom.current().nextFloat() * 0.1f);
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace(own ? style.sound() : look.sound)), pitch, loud));
	}

	private static void hear() {
		Config.KillLook look = Config.get().kill(Kind.SLAYER);
		KillStyles.Style style = KillStyles.byId(look.style);
		sound(look, style == null ? KillStyles.ALL.getFirst() : style, 1);
	}

	// ------------------------------------------------------------------ drawing

	private void render(LevelRenderContext context) {
		if (playing.isEmpty()) return;
		long now = Util.getMillis();
		var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
		Vec3 eye = camera.position();
		Vector3f right = new Vector3f(camera.leftVector()).negate(), up = new Vector3f(camera.upVector()), ahead = new Vector3f(camera.forwardVector());
		int many = playing.size();
		playing.removeIf(k -> (now - k.start) / 1000.0 * k.fx.speed / 100.0 >= k.style.life());
		for (Playing k : playing) {
			double x = k.at.x - eye.x, y = k.at.y - eye.y, z = k.at.z - eye.z, high = 1.2 * k.scale, reach = 5 * k.scale * k.fx.size / 100.0;
			double front = x * ahead.x + (y + high) * ahead.y + z * ahead.z, away = Math.sqrt(x * x + (y + high) * (y + high) + z * z);
			if (front < -reach || away > FAR) continue;
			// Right on top of you it thins out, so it's never in the way of what's behind it.
			k.fx.opacity = (int) Math.round(k.opacity * Math.clamp((away - 0.8) / 1.8, 0.25, 1));
			double detail = Math.clamp(1.15 - away / (45 * k.scale), 0.4, 1) * (k.kind == Kind.MOB && lighter.on() ? 0.65 : 1) * (many > 8 ? 0.7 : 1);
			Glow glow = new Glow(k.fx, (now - k.start) / 1000.0, detail, right, up, new Vector3f((float) -x, (float) -y, (float) -z), false);
			glow.hue = k.seed % 100 / 100.0;
			if (!KillStyles.draw(k.style, glow, k.scale, k.seed) || glow.count() == 0) continue;
			PoseStack pose = new PoseStack();
			pose.last().set(context.poseStack().last());
			pose.translate(x, y, z);
			if (ParticleCosmetics.solid() != null && glow.solid()) context.submitNodeCollector().submitCustomGeometry(pose, ParticleCosmetics.solid(), glow::writeSolid);
			context.submitNodeCollector().submitCustomGeometry(pose, ParticleCosmetics.type(), glow::write);
		}
	}
}
