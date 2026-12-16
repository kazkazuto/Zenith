package dev.zenith.api;

import dev.zenith.Config;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** The rows of the settings menu, for an add-on's page to draw. Each takes where to start and gives back where the next one goes. */
public interface Rows {
	int section(GuiGraphicsExtractor g, int x, int y, String label);

	int noteRow(GuiGraphicsExtractor g, int x, int y, int w, String text);

	int toggleRow(GuiGraphicsExtractor g, int x, int y, int w, String id, String label, String description, boolean value, Consumer<Boolean> set);

	int sliderRow(GuiGraphicsExtractor g, int x, int y, int w, String id, String label, String description, int value, int min, int max, String unit, IntConsumer set);

	int sliderRow(GuiGraphicsExtractor g, int x, int y, int w, String id, String label, String description, int value, int min, int max, IntFunction<String> shown, IntConsumer set);

	int segmentRow(GuiGraphicsExtractor g, int x, int y, int w, String id, String label, String description, String[] labels, int selected, IntConsumer set);

	int choiceRow(GuiGraphicsExtractor g, int x, int y, int w, String id, String label, String description, String value, IntConsumer cycle);

	int buttonRow(GuiGraphicsExtractor g, int x, int y, int w, String id, String label, String description, String button, Runnable press);

	int keyRow(GuiGraphicsExtractor g, int x, int y, int w, String id, String label, String description, KeyMapping key, boolean dim);

	int colorRow(GuiGraphicsExtractor g, int x, int y, int w, String id, String label, String description, int[] palette, int current, IntConsumer set);

	int configText(GuiGraphicsExtractor g, int x, int y, int w, String id, String label, String description, Supplier<String> get, Consumer<String> set, int max);

	/** A key you press to set, then an arrow and a text box: "[Set key] → /tp [player name]". */
	int commandKeyRow(GuiGraphicsExtractor g, int x, int y, int w, Config.CommandBind bind, String arrow, Supplier<String> get, Consumer<String> set, String hint, int max, String id);

	/** A box to add names with, and the names added as chips you can remove. {@code detail} gives a short note after a name (or ""). */
	int nameList(GuiGraphicsExtractor g, int x, int y, int w, String addHint, List<String> names, Consumer<String> add, Consumer<String> remove,
				 Function<String, String> detail, IntSupplier dot, String emptyTitle, String emptyHint);

	/** Marks the next row as new, when its page is. */
	void markNew();

	/** True when plain rows can be drawn: not searching, not folded. */
	boolean plain();

	/** True when a list can be drawn: its section isn't folded, and a search (if any) matched the section. */
	boolean listVisible();

	void open(Screen screen);
}
