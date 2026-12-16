package dev.zenith.ui;

import dev.zenith.Config;
import dev.zenith.feature.AutoClicker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/** Small pills for whatever is running: freecam, each clicker, ESP. Movable in the HUD editor. */
public final class StatusHud implements Hud.Element {
	@Override
	public boolean switchedOn() {
		return Config.get().statusHud;
	}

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
			pills.add(new Pill("AFK", Theme.ACCENT_2));
			pills.add(new Pill("Left · 10 CPS", Theme.GOOD));
			pills.add(new Pill("Waypoint · 24m", Theme.ACCENT));
			return pills;
		}
		Minecraft mc = Minecraft.getInstance();
		Config c = Config.get();
		if (!c.statusHud || mc.options.hideGui || mc.player == null || mc.screen instanceof ZenithScreen || mc.screen instanceof HudEditorScreen) return pills;
		// Anything the array list is showing is left out here.
		for (dev.zenith.api.Ext.Pill p : dev.zenith.api.Ext.pills()) {
			String label = p.label().get();
			if (label != null && !ArrayListHud.shows(p.id())) pills.add(new Pill(label, p.color().getAsInt()));
		}
		if (c.clickerEnabled) {
			if (!ArrayListHud.shows("clickleft")) side(pills, "Left", AutoClicker.LEFT);
			if (!ArrayListHud.shows("clickright")) side(pills, "Right", AutoClicker.RIGHT);
		}
		return pills;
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
			HudStyle.panel(g, x, y, w, 13);
			Draw.circle(g, x + 8, y + 6, 2, p.dot);
			Draw.text(g, font, p.text, x + 13, y + 3, HudStyle.text());
			y += 16;
		}
	}
}
