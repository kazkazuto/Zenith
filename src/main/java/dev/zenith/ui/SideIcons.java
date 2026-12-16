package dev.zenith.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Small 9 by 9 pictures for the menu's sections. */
final class SideIcons {
	private SideIcons() {
	}

	static void draw(GuiGraphicsExtractor g, String group, int x, int y, int c) {
		switch (group) {
			case "General" -> {
				// Three sliders.
				Draw.rect(g, x, y + 1, 9, 1, c);
				Draw.rect(g, x, y + 4, 9, 1, c);
				Draw.rect(g, x, y + 7, 9, 1, c);
				Draw.rect(g, x + 5, y, 2, 3, c);
				Draw.rect(g, x + 2, y + 3, 2, 3, c);
				Draw.rect(g, x + 6, y + 6, 2, 3, c);
			}
			case "Chat" -> {
				Draw.rect(g, x, y + 1, 9, 6, c);
				Draw.rect(g, x + 1, y + 7, 2, 2, c);
				Draw.rect(g, x + 2, y + 3, 5, 1, 0x80000000);
				Draw.rect(g, x + 2, y + 5, 3, 1, 0x80000000);
			}
			case "Social" -> {
				Draw.circle(g, x + 2, y + 3, 2, c);
				Draw.circle(g, x + 6, y + 3, 2, c);
				Draw.rect(g, x, y + 6, 5, 3, c);
				Draw.rect(g, x + 4, y + 6, 5, 3, c);
			}
			case "DragSim" -> {
				// A diamond.
				for (int r = 0; r < 9; r++) {
					int half = r < 5 ? r : 8 - r;
					Draw.rect(g, x + 4 - half, y + r, half * 2 + 1, 1, c);
				}
			}
			case "Items" -> {
				// A chest.
				Draw.rect(g, x + 1, y + 1, 7, 2, c);
				Draw.rect(g, x, y + 3, 9, 6, c);
				Draw.rect(g, x, y + 4, 9, 1, 0x80000000);
				Draw.rect(g, x + 4, y + 3, 1, 3, 0x80000000);
			}
			case "Visuals" -> {
				Draw.rect(g, x, y + 3, 9, 3, c);
				Draw.rect(g, x + 2, y + 2, 5, 5, c);
				Draw.rect(g, x + 3, y + 3, 3, 3, 0xFF000000 | 0x14151C);
				Draw.rect(g, x + 4, y + 4, 1, 1, c);
			}
			case "Capes" -> {
				Draw.rect(g, x + 1, y, 7, 2, c);
				Draw.rect(g, x + 1, y + 2, 7, 2, c);
				Draw.rect(g, x, y + 4, 9, 3, c);
				Draw.rect(g, x, y + 7, 3, 2, c);
				Draw.rect(g, x + 4, y + 7, 5, 2, c);
			}
			case "Staff" -> {
				Draw.rect(g, x + 1, y, 7, 5, c);
				Draw.rect(g, x + 2, y + 5, 5, 2, c);
				Draw.rect(g, x + 3, y + 7, 3, 1, c);
				Draw.rect(g, x + 4, y + 8, 1, 1, c);
			}
			default -> Draw.rect(g, x + 2, y + 2, 5, 5, c);
		}
	}
}
