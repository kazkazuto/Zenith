package dev.zenith.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.*;

import java.util.*;

/** A small menu at the cursor, for right-clicking a player. */
public final class PopMenu {
	private record Item(String label, int color, String confirm, Runnable run) {
	}

	private final String title;
	private final List<Item> items = new ArrayList<>();
	private final int atX, atY;
	private int x, y, w, h, sure = -1;

	public PopMenu(String title, int x, int y) {
		this.title = title;
		atX = x;
		atY = y;
	}

	public PopMenu add(String label, Runnable run) {
		items.add(new Item(label, Theme.TEXT, null, run));
		return this;
	}

	/** One that takes a second click, showing {@code confirm} in between. */
	public PopMenu risky(String label, String confirm, Runnable run) {
		items.add(new Item(label, 0xFFFF9AA9, confirm, run));
		return this;
	}

	public void draw(GuiGraphicsExtractor g, int mx, int my) {
		Font f = Minecraft.getInstance().font;
		w = f.width(title) + 30;
		for (Item i : items) w = Math.max(w, Math.max(f.width(i.label), i.confirm == null ? 0 : f.width(i.confirm)) + 18);
		h = 22 + items.size() * 15;
		x = Math.clamp(atX, 2, Math.max(2, g.guiWidth() - w - 2));
		y = Math.clamp(atY, 2, Math.max(2, g.guiHeight() - h - 2));
		g.nextStratum();
		Draw.round(g, x - 2, y, w + 4, h + 3, 7, 0x40000000);
		FriendsScreen.gradient(g, x, y, w, h, 6, FriendsScreen.base(false), FriendsScreen.base(true));
		Draw.roundOutline(g, x, y, w, h, 6, 0x38FFFFFF);
		dev.zenith.feature.Heads.draw(g, title, x + 6, y + 5, 10, FriendsScreen.cardColor());
		Draw.text(g, f, title, x + 19, y + 6, Theme.TEXT);
		for (int i = 0; i < items.size(); i++) {
			Item it = items.get(i);
			int iy = y + 19 + i * 15;
			boolean over = Draw.inside(mx, my, x + 3, iy, w - 6, 15);
			if (over || sure == i) Draw.round(g, x + 3, iy, w - 6, 15, 4, sure == i ? 0x40FF5577 : 0x24FFFFFF);
			Draw.text(g, f, sure == i ? it.confirm : it.label, x + 9, iy + 4, it.color);
		}
	}

	/** Whether the menu should close after this click. */
	public boolean click(double mx, double my) {
		for (int i = 0; i < items.size(); i++) {
			if (!Draw.inside(mx, my, x + 3, y + 19 + i * 15, w - 6, 15)) continue;
			Item it = items.get(i);
			if (it.confirm != null && sure != i) {
				sure = i;
				return false;
			}
			it.run.run();
			return true;
		}
		return !Draw.inside(mx, my, x, y, w, h);
	}
}
