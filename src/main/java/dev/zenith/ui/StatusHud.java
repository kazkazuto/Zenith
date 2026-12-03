package dev.zenith.ui;

import dev.zenith.Config;
import dev.zenith.feature.AutoClicker;
import dev.zenith.feature.Freecam;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/** Small pills for whatever is running: freecam, each clicker, ESP. Movable in the HUD editor. */
public final class StatusHud implements Hud.Element {
	private record Pill(String text, int dot) {
	}

	@Override
	public String id() {
		return "status";
	}

	@Override
	public String name() {
		return "Status";
	}

	@Override
	public float defaultX() {
		return 0.005f;
	}

	@Override
	public float defaultY() {
		return 0.01f;
	}

	private List<Pill> pills(boolean sample) {
		List<Pill> pills = new ArrayList<>();
		if (sample) {
			pills.add(new Pill("Freecam", Theme.ACCENT_2));
			pills.add(new Pill("Left · 10 CPS", Theme.GOOD));
			pills.add(new Pill("ESP · 2", Config.get().espColor));
			return pills;
		}
		Minecraft mc = Minecraft.getInstance();
		Config c = Config.get();
		if (!c.statusHud || mc.options.hideGui || mc.player == null || mc.screen instanceof ZenithScreen || mc.screen instanceof HudEditorScreen) return pills;
		// Anything the array list is showing is left out here.
		if (Freecam.active() && !ArrayListHud.shows("freecam")) pills.add(new Pill("Freecam", Theme.ACCENT_2));
		if (dev.zenith.feature.FlySpeed.boosted() && !ArrayListHud.shows("fly")) pills.add(new Pill("Fly · " + fmt(dev.zenith.feature.FlySpeed.multiplier()) + "×", Theme.ACCENT_2));
		if (c.clickerEnabled) {
			if (!ArrayListHud.shows("clickleft")) side(pills, "Left", AutoClicker.LEFT);
			if (!ArrayListHud.shows("clickright")) side(pills, "Right", AutoClicker.RIGHT);
		}
		if (c.espEnabled && (c.espAll || !c.espTargets.isEmpty()) && !ArrayListHud.shows("esp")) pills.add(new Pill(c.espAll ? "ESP · all" : "ESP · " + c.espTargets.size(), c.espColor));
		return pills;
	}

	private static String fmt(float f) {
		return f == Math.round(f) ? String.valueOf(Math.round(f)) : String.valueOf(f);
	}

	private static void side(List<Pill> pills, String name, AutoClicker.Side side) {
		if (!side.toggledOn() && !side.running()) return;
		pills.add(new Pill(name + " · " + side.cps() + " CPS", side.running() ? Theme.GOOD : Theme.MUTED));
	}

	@Override
	public int[] size(boolean sample) {
		List<Pill> pills = pills(sample);
		if (pills.isEmpty()) return null;
		Font font = Minecraft.getInstance().font;
		int w = 0;
		for (Pill p : pills) w = Math.max(w, font.width(p.text) + 16);
		return new int[]{w, pills.size() * 16 - 3};
	}

	@Override
	public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
		Font font = Minecraft.getInstance().font;
		for (Pill p : pills(sample)) {
			int w = font.width(p.text) + 16;
			Draw.round(g, x, y, w, 13, 6, 0xC0111319);
			Draw.circle(g, x + 7, y + 6, 2, p.dot);
			Draw.text(g, font, p.text, x + 12, y + 3, Theme.TEXT);
			y += 16;
		}
	}
}
