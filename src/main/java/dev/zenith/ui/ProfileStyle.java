package dev.zenith.ui;

import dev.zenith.Config;
import dev.zenith.profile.ProfileScreen.Hit;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/** Profile-local controls using the same panel and color picker as Friends. */
public final class ProfileStyle {
	private ColorPicker picker;
	private int panelStart, panelEnd;
	private int sliderX, sliderY, sliderW;
	private boolean dragging;

	private static boolean glass(Config c) {
		return c.profileFrosted == null ? c.friendsFrosted : c.profileFrosted;
	}

	private static int color(Config c, boolean end) {
		return switch (c.profileBg) {
			case 1 -> 0xFF000000;
			case 2 -> 0xFF000000 | (end && c.profileBgEnd >= 0 ? c.profileBgEnd : c.profileBgColor);
			default -> FriendsScreen.base(end);
		};
	}

	public void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		Config c = Config.get();
		int a = color(c, false), b = color(c, true);
		if (c.profileBg == 2) {
			a = Anim.lerpColor(0xFF080B14, a, .40f);
			b = Anim.lerpColor(0xFF080B14, b, .40f);
		}
		panelStart = a;
		panelEnd = b;
		FriendsScreen.panel(g, x, y, w, h, a, b, glass(c), Math.clamp(c.profileBgOpacity, 20, 100) / 100f);
	}

	public void tooltip(GuiGraphicsExtractor g, Font font, MenuTooltip tip, int mx, int my, int width, int height) {
		tip.draw(g, font, mx, my, width, height, panelStart, panelEnd, panelStart, -1, my, my);
	}

	private void button(GuiGraphicsExtractor g, Font f, List<Hit> hits, int x, int y, int w,
						String text, boolean active, int mx, int my, Runnable action) {
		boolean hover = picker == null && Draw.inside(mx, my, x, y, w, 16);
		Draw.round(g, x, y, w, 16, 5, active ? FriendsScreen.accent(x, y) : hover ? 0x30FFFFFF : 0x17FFFFFF);
		Draw.textCentered(g, f, text, x + w / 2, y + 4, active ? 0xFF09111F : Theme.TEXT);
		hits.add(new Hit(x, y, w, 16, () -> { action.run(); Config.save(); }));
	}

	public void settings(GuiGraphicsExtractor g, Font f, int x, int y, int w, int h, int mx, int my, List<Hit> hits) {
		Config c = Config.get();
		int step = Math.clamp(h / 7, 21, 33), right = x + w - 6;
		String[] labels = {"Background", "Gradient", "Frosted glass", "Opacity", "Skill bars", "Rainbow at max", "Player model"};
		for (int i = 0; i < labels.length; i++) {
			int by = y + i * step;
			Draw.round(g, x, by, w, step - 2, 5, 0x10FFFFFF);
			Draw.text(g, f, labels[i], x + 7, by + (step - 10) / 2, Theme.TEXT);
		}
		int by = y + (step - 18) / 2;
		int size = Math.min(66, (w - 76) / 3);
		for (int i = 0; i < 3; i++) {
			int mode = i;
			button(g, f, hits, right - (3 - i) * size, by, size - 2,
					(size < 45 ? List.of("Sync", "Blk", "Hex") : List.of("Friends", "Black", "Custom")).get(i), c.profileBg == i, mx, my, () -> c.profileBg = mode);
		}
		int px = x + (w - ColorPicker.WIDTH) / 2, py = y + (h - ColorPicker.HEIGHT) / 2;
		for (int i = 0; i < 2; i++) {
			boolean end = i == 1;
			int swatch = w < 211 ? 38 : 68;
			int bx = right - (2 - i) * swatch, rgb = end && c.profileBgEnd >= 0 ? c.profileBgEnd : c.profileBgColor;
			button(g, f, hits, bx, by + step, swatch - 3, swatch < 68 ? "" : "    " + ColorPicker.hex(rgb), false, mx, my,
					() -> picker = new ColorPicker(end ? "End color" : "Start color", px, py, rgb, value -> {
						if (c.profileBgEnd < 0) c.profileBgEnd = c.profileBgColor;
						if (end) c.profileBgEnd = value & 0xFFFFFF;
						else c.profileBgColor = value & 0xFFFFFF;
						c.profileBg = 2;
					}));
			Draw.round(g, bx + 5, by + step + 3, swatch < 68 ? 25 : 10, 10, 3, rgb | 0xFF000000);
		}
		button(g, f, hits, right - 40, by + 2 * step, 38, glass(c) ? "On" : "Off", glass(c), mx, my, () -> c.profileFrosted = !glass(c));
		sliderW = Math.min(w - 108, 140);
		sliderX = right - sliderW - 4;
		sliderY = by + 3 * step;
		int fill = Math.round(sliderW * Math.clamp((c.profileBgOpacity - 20) / 80f, 0f, 1f));
		Draw.textRight(g, f, c.profileBgOpacity + "%", sliderX - 9, sliderY + 4, Theme.MUTED);
		Draw.round(g, sliderX, sliderY + 6, sliderW, 4, 2, 0x38FFFFFF);
		Draw.round(g, sliderX, sliderY + 6, fill, 4, 2, FriendsScreen.accent(x, sliderY));
		Draw.circle(g, sliderX + fill, sliderY + 8, 4, 0xFFFFFFFF);
		for (int i = 0; i < 3; i++) {
			int mode = i;
			button(g, f, hits, right - (3 - i) * size, by + 4 * step, size - 2,
					(size < 45 ? List.of("Auto", "RGB", "Hex") : List.of("Accent", "Rainbow", "Custom")).get(i), c.profileBar == i, mx, my, () -> {
						if (mode != 2) c.profileBar = mode;
						else picker = new ColorPicker("Skill bars", px, py, c.profileBarColor, value -> {
							c.profileBarColor = value & 0xFFFFFF;
							c.profileBar = 2;
						});
					});
		}
		button(g, f, hits, right - 40, by + 5 * step, 38, c.profileMaxRainbow ? "On" : "Off", c.profileMaxRainbow, mx, my, () -> c.profileMaxRainbow = !c.profileMaxRainbow);
		button(g, f, hits, right - 40, by + 6 * step, 38, c.profileModel ? "On" : "Off", c.profileModel, mx, my, () -> c.profileModel = !c.profileModel);
		if (picker != null) picker.drawEditable(g, f);
	}

	public boolean click(Font f, double x, double y) {
		if (picker != null) {
			if (picker.over(x, y)) picker.clickEditable(f, x, y);
			else close();
			return true;
		}
		dragging = sliderW > 0 && Draw.inside(x, y, sliderX - 4, sliderY, sliderW + 8, 16);
		return drag(x, y);
	}

	public boolean drag(double x, double y) {
		if (picker != null) picker.drag(x, y);
		else if (dragging) Config.get().profileBgOpacity = Math.clamp(20 + (int)Math.round((x - sliderX) * 80 / sliderW), 20, 100);
		else return false;
		return true;
	}

	public void release() {
		if (picker != null) picker.release();
		if (dragging) Config.save();
		dragging = false;
	}

	public void close() {
		release();
		if (picker != null) Config.save();
		picker = null;
	}

	public boolean key(KeyEvent e) {
		if (picker == null) return false;
		if (e.key() == GLFW.GLFW_KEY_ESCAPE || e.key() == GLFW.GLFW_KEY_ENTER) close();
		else picker.key(e);
		return true;
	}

	public boolean input(String text) {
		if (picker == null) return false;
		picker.input(text);
		return true;
	}
}
