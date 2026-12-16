package dev.zenith.feature.combat;

import dev.zenith.core.Category;
import dev.zenith.core.Entities;
import dev.zenith.feature.Panel;
import dev.zenith.ui.Draw;
import dev.zenith.ui.HudStyle;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Your slayer boss's name tag as a HUD panel: whose it is, its level, health, phase and timer, in the server's colors.
 * The boss is found by the "(your name)'s SLAYER BOSS" the server floats over it.
 */
public final class SlayerBoss extends Panel {
	private List<FormattedCharSequence> lines = List.of();
	private long seen;

	public SlayerBoss() {
		super("slayerBoss", "Slayer Boss", "Your slayer boss's health, level and timer on screen, as its name tag says them.", Category.COMBAT, true, 0.02f, 0.58f);
	}

	@Override
	public void init() {
		super.init();
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
	}

	private void tick(Minecraft mc) {
		if (!enabled() || mc.level == null || mc.player == null) return;
		String mine = mc.getUser().getName() + "'s SLAYER BOSS";
		Entity tag = null;
		for (Entity e : mc.level.entitiesForRendering()) {
			if (Entities.name(e).contains(mine)) {
				tag = e;
				break;
			}
		}
		if (tag == null) return;
		// The rest of the tag is in the same text, or in others riding the same boss or floating with it.
		List<Entity> parts = new ArrayList<>();
		parts.add(tag);
		AABB around = new AABB(tag.position(), tag.position()).inflate(0.4, 1.5, 0.4);
		for (Entity e : mc.level.getEntities(tag, around)) {
			if (e instanceof Display.TextDisplay || e.isInvisible() && e.getCustomName() != null) parts.add(e);
		}
		parts.sort(Comparator.comparingDouble((Entity e) -> -e.getY()));
		List<FormattedCharSequence> out = new ArrayList<>();
		for (Entity e : parts) {
			Component text = e instanceof Display.TextDisplay d ? d.getText() : e.getCustomName();
			if (text == null) continue;
			for (FormattedCharSequence line : mc.font.split(text, 320)) if (mc.font.width(line) > 0) out.add(line);
		}
		lines = out;
		seen = System.currentTimeMillis();
	}

	private List<FormattedCharSequence> current(boolean sample) {
		if (enabled() && System.currentTimeMillis() - seen < 1_000) return lines;
		if (!sample) return List.of();
		List<FormattedCharSequence> out = new ArrayList<>();
		for (String line : new String[]{"§f4:28", "§cYour SLAYER BOSS", "§7[Lv140] §cEndermauler", "§a7.5B§f/§a15B§c❤"})
			out.add(Component.literal(line).getVisualOrderText());
		return out;
	}

	@Override
	protected List<Row> rows(boolean sample) {
		return List.of();
	}

	@Override
	public int[] size(boolean sample) {
		List<FormattedCharSequence> show = current(sample);
		if (show.isEmpty()) return null;
		Font font = Minecraft.getInstance().font;
		int w = font.width(name()) + 16;
		for (FormattedCharSequence line : show) w = Math.max(w, font.width(line) + 14);
		return new int[]{w, 17 + show.size() * 10};
	}

	@Override
	public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
		int[] size = size(sample);
		if (size == null) return;
		Font font = Minecraft.getInstance().font;
		HudStyle.panel(g, x, y, size[0], size[1]);
		Draw.text(g, font, name(), x + 7, y + 4, HudStyle.accent(x, y));
		int at = y + 15;
		for (FormattedCharSequence line : current(sample)) {
			g.text(font, line, x + (size[0] - font.width(line)) / 2, at, 0xFFFFFFFF);
			at += 10;
		}
	}
}
