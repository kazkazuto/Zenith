package dev.zenith.feature.combat;

import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.Entities;
import dev.zenith.core.Feature;
import dev.zenith.core.MobGlow;
import dev.zenith.core.World;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ChoiceSetting;
import dev.zenith.setting.ColorSetting;
import dev.zenith.setting.IntSetting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

/** Lights up Wolf Slayer's wolves, mini bosses and bosses, each in its own color. Walls still hide them. */
public final class WolfGlow extends Feature {
	private static final Pattern MINI = Pattern.compile("\\b(?:Pack Enforcer|Sven Follower|Sven Alpha)\\b"), BOSS = Pattern.compile("\\b(?:Sven Packmaster|Fenrir)\\b");

	private final ChoiceSetting<GlowStyle> style = add(new ChoiceSetting<>("style", "Style", "Glow is the game's own Glowing outline, around the mob's shape. Hitbox draws a box around it. Walls hide both.", GlowStyle.GLOW));
	private final BoolSetting mobs = add(new BoolSetting("mobs", "Wolves", "Wolves, Old Wolves, Pack Spirits, Howling Spirits and Souls of the Alpha in the Ruins.", true));
	private final ColorSetting mobColor = add(new ColorSetting("mobColor", "Wolf color", "The color of ordinary wolves.", 0xFFBFD8FF));
	private final BoolSetting minis = add(new BoolSetting("minis", "Mini bosses", "Pack Enforcer, Sven Follower and Sven Alpha.", true));
	private final ColorSetting miniColor = add(new ColorSetting("miniColor", "Mini boss color", "The color of mini bosses.", 0xFFFFAA00));
	private final BoolSetting bosses = add(new BoolSetting("bosses", "Slayer bosses", "Sven Packmaster and Fenrir.", true));
	private final ColorSetting bossColor = add(new ColorSetting("bossColor", "Boss color", "The color of the slayer bosses.", 0xFFFF5555));
	private final IntSetting range = add(new IntSetting("range", "Range", "How far away they light up.", 40, 8, 64, " blocks"));

	/** What each wolf near you is: its color, by entity id. Read a few times a second from the name tags. */
	private Map<Integer, ColorSetting> lit = Map.of();
	private int ticks;

	public WolfGlow() {
		super("wolfGlow", "Wolf Slayer Glow", "Lights up Wolf Slayer's wolves, mini bosses and bosses in colors you pick. Walls hide it, like anything else you can't see.", Category.COMBAT, false);
	}

	@Override
	public void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++ticks % 4 == 0) lit = enabled() && mc.level != null && mc.player != null ? find(mc) : Map.of();
		});
		MobGlow.add(e -> {
			ColorSetting color = style.get() == GlowStyle.GLOW && enabled() ? lit.get(e.getId()) : null;
			return color == null ? -1 : color.get() & 0xFFFFFF;
		});
		World.paintFrame(() -> {
			if (style.get() != GlowStyle.HITBOX || !enabled() || lit.isEmpty()) return;
			for (Entity e : Minecraft.getInstance().level.entitiesForRendering()) {
				ColorSetting color = lit.get(e.getId());
				if (color != null) GlowStyle.hitbox(e, color.get(), true);
			}
		});
	}

	private Map<Integer, ColorSetting> find(Minecraft mc) {
		Map<Integer, ColorSetting> found = new HashMap<>();
		boolean ruins = Area.place() == Area.Place.RUINS;
		if (!ruins && Area.place() != Area.Place.HUB) return found;
		double reach = range.get() * (double) range.get();
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e.distanceToSqr(mc.player) > reach + 64) continue;
			if (ruins && mobs.on() && wolf(e)) found.putIfAbsent(e.getId(), mobColor);
			String name = Entities.name(e);
			if (name.isEmpty()) continue;
			boolean boss = BOSS.matcher(name).find(), mini = !boss && MINI.matcher(name).find();
			if (!boss && !mini) continue;
			Entity mob = Entities.owner(e, WolfGlow::wolf);
			if (mob == null) continue;
			if (boss ? bosses.on() : minis.on()) found.put(mob.getId(), boss ? bossColor : miniColor);
			else found.put(mob.getId(), null);
		}
		found.values().removeIf(java.util.Objects::isNull);
		found.keySet().removeIf(id -> mc.level.getEntity(id) == null || mc.level.getEntity(id).distanceToSqr(mc.player) > reach);
		return found;
	}

	private static boolean wolf(Entity e) {
		return e.getType() == EntityType.WOLF && e instanceof LivingEntity l && l.isAlive();
	}
}
