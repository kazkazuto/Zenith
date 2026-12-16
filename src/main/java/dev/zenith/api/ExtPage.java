package dev.zenith.api;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** A page of the settings menu that an add-on brings. */
public interface ExtPage {
	String id();

	String title();

	String description();

	/** Whether this page shows in the menu at all. */
	boolean visible();

	/** Whether the dot beside the page lights up. */
	boolean marked();

	/** Draws the page's rows from {@code y}; returns where the last one ends. */
	int render(Rows rows, GuiGraphicsExtractor g, int x, int y, int w);
}
