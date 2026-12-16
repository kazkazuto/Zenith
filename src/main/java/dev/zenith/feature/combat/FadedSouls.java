package dev.zenith.feature.combat;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.Text;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.IntSetting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** Draws raised souls see-through so they don't block your view. */
public final class FadedSouls extends Feature {
	private static final Pattern SOUL = Pattern.compile("\\(\\S+['’]s soul\\)");
	private static FadedSouls instance;

	private final IntSetting opacity = add(new IntSetting("opacity", "Soul opacity", "How solid souls are drawn. 0 hides them.", 30, 0, 100, "%"));
	private final BoolSetting hideTags = add(new BoolSetting("hideTags", "Hide soul tags", "Hides the souls' name tags too.", true));

	private final Set<Integer> souls = new HashSet<>(), tags = new HashSet<>();
	private int ticks;

	public FadedSouls() {
		super("fadedSouls", "Faded Souls", "Draws raised souls see-through so they don't block your view.", Category.COMBAT, false);
		instance = this;
	}

	@Override
	public void init() {
		ClientTickEvents.END_CLIENT_TICK.register(this::scan);
	}

	private void scan(Minecraft mc) {
		if (++ticks % 4 != 0) return;
		souls.clear();
		tags.clear();
		if (!enabled() || mc.level == null) return;
		List<Entity> loose = new ArrayList<>();
		List<LivingEntity> bodies = new ArrayList<>();
		for (Entity e : mc.level.entitiesForRendering()) {
			boolean body = e instanceof LivingEntity && !(e instanceof ArmorStand) && !(e instanceof Player) && !e.isInvisible();
			String name = e instanceof Display.TextDisplay t ? Text.plain(t.getText()) : e.getCustomName() == null ? "" : Text.plain(e.getCustomName());
			// Some servers send the tag back to front.
			if (SOUL.matcher(name).find() || SOUL.matcher(new StringBuilder(name).reverse()).find()) {
				tags.add(e.getId());
				if (body) souls.add(e.getId());
				else if (e.getVehicle() instanceof LivingEntity v && !(v instanceof ArmorStand) && !(v instanceof Player)) {
					souls.add(v.getId());
					tags.add(v.getId());
				} else loose.add(e);
			} else if (body) bodies.add((LivingEntity) e);
		}
		for (Entity tag : loose) {
			LivingEntity best = null;
			double bestSq = .5625;
			for (LivingEntity b : bodies) {
				double up = tag.getY() - b.getY(), dx = b.getX() - tag.getX(), dz = b.getZ() - tag.getZ(), sq = dx * dx + dz * dz;
				if (up < -.5 || up > 4.5 || sq >= bestSq || souls.contains(b.getId())) continue;
				best = b;
				bestSq = sq;
			}
			if (best != null) {
				souls.add(best.getId());
				tags.add(best.getId());
			}
		}
	}

	/** How solid to draw this creature, or -1 to draw it as usual. */
	public static float alpha(Entity e) {
		if (instance == null || !instance.enabled() || instance.opacity.get() >= 100 || !instance.souls.contains(e.getId())) return -1f;
		return instance.opacity.get() / 100f;
	}

	public static boolean hideTag(Entity e) {
		return instance != null && instance.enabled() && instance.hideTags.on() && instance.tags.contains(e.getId());
	}
}
