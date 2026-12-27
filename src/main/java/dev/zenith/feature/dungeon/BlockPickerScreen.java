package dev.zenith.feature.dungeon;

import dev.zenith.ui.FrostedScreen;
import dev.zenith.ui.Draw;
import dev.zenith.ui.MenuTooltip;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Funny Map's block picker: every block in the game in a searchable grid. Click one to place it in edit mode; the
 * blocks you've used lately sit in a row at the top.
 */
public final class BlockPickerScreen extends FrostedScreen {
	private static final int CELL = 20;
	private static final List<Block> ALL = new ArrayList<>();
	private final Screen parent;
	private EditBox search;
	private List<Block> shown = List.of();
	private float scroll;

	/** The heading, or null to name the block chosen now. */
	private final String heading;
	private final java.util.function.Consumer<Block> picked;

	/** With no heading: the one chosen now is named at the top, and these have a row of their own. */
	private java.util.function.Supplier<Block> current;
	private List<Block> lately = List.of();

	public BlockPickerScreen(Screen parent, String heading, java.util.function.Consumer<Block> picked,
			java.util.function.Supplier<Block> current, List<Block> lately) {
		this(parent, heading, picked);
		this.current = current;
		this.lately = lately;
	}

	public BlockPickerScreen(Screen parent, String heading, java.util.function.Consumer<Block> picked) {
		super(Component.literal("Pick a block"));
		this.parent = parent;
		this.heading = heading;
		this.picked = picked;
		if (ALL.isEmpty()) for (Block b : BuiltInRegistries.BLOCK) if (!b.defaultBlockState().isAir()) ALL.add(b);
	}

	@Override
	protected void init() {
		String was = search == null ? "" : search.getValue();
		search = glassField(width / 2 - 100, 28, 200, 16, Component.literal("Search blocks"));
		search.setHint(Component.literal("Search blocks…"));
		search.setValue(was);
		search.setResponder(s -> filter());
		addRenderableWidget(search);
		setInitialFocus(search);
		filter();
	}

	private void filter() {
		String q = search.getValue().toLowerCase(Locale.ROOT).replace(" ", "");
		List<Block> out = new ArrayList<>();
		for (Block b : ALL) {
			String name = b.getName().getString().toLowerCase(Locale.ROOT).replace(" ", "");
			String id = BuiltInRegistries.BLOCK.getKey(b).getPath().replace("_", "");
			if (q.isEmpty() || name.contains(q) || id.contains(q)) out.add(b);
		}
		shown = out;
		scroll = 0;
	}

	private int cols() {
		return Math.max(4, Math.min(18, (width - 40) / CELL));
	}

	private int gridX() {
		return (width - cols() * CELL) / 2;
	}

	private static final int RECENT_Y = 54, GRID_Y = 84;

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractBackground(g,mouseX,mouseY,partialTick);
		glassPanel(g,4,4,width-8,height-8);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		Draw.textCentered(g, font, heading != null ? heading : "§dPick a block §7(now: §f" + current.get().getName().getString() + "§7)", width / 2, 12, 0xFFFFFFFF);
		String hover = null;
		int gx = gridX(), cols = cols();
		// Lately used.
		List<Block> recent = lately;
		if (!recent.isEmpty()) g.text(font, "§7Recent", gx, RECENT_Y - 10 + 2, 0xFFFFFFFF, true);
		for (int i = 0; i < recent.size() && i < cols; i++) {
			int x = gx + i * CELL, y = RECENT_Y;
			hover = cell(g, recent.get(i), x, y, mouseX, mouseY, hover);
		}
		// Everything, scrolled.
		int top = GRID_Y, bottom = height - 18;
		g.enableScissor(0, top, width, bottom);
		int rows = (shown.size() + cols - 1) / cols;
		for (int i = 0; i < shown.size(); i++) {
			int x = gx + (i % cols) * CELL, y = top + (i / cols) * CELL - Math.round(scroll);
			if (y + CELL < top || y > bottom) continue;
			hover = cell(g, shown.get(i), x, y, mouseX, mouseY >= top && mouseY < bottom ? mouseY : -999, hover);
		}
		g.disableScissor();
		Draw.textCentered(g, font, "§7" + shown.size() + " blocks  ·  click one to " + (heading != null ? "pick" : "place") + " it  ·  Esc to go back", width / 2, height - 13, 0xFFFFFFFF);
		if (rows * CELL > bottom - top) {
			float max = rows * CELL - (bottom - top);
			int bh = Math.max(12, (bottom - top) * (bottom - top) / (rows * CELL));
			int by = top + Math.round((bottom - top - bh) * (scroll / max));
			g.fill(gx + cols * CELL + 4, by, gx + cols * CELL + 6, by + bh, 0x80FFFFFF);
		}
		if (hover != null) MenuTooltip.panel(g, font, hover, mouseX, mouseY, width, height);
	}

	private String cell(GuiGraphicsExtractor g, Block b, int x, int y, int mx, int my, String hover) {
		boolean over = mx >= x && mx < x + CELL && my >= y && my < y + CELL;
		boolean chosen = current != null && current.get() == b;
		Draw.round(g,x+1,y+1,CELL-2,CELL-2,4,chosen ? 0xB56B73DA : over ? 0x50FFFFFF : 0x22FFFFFF);
		ItemStack icon = new ItemStack(b.asItem());
		if (icon.isEmpty() || icon.is(Items.AIR)) {
			// Blocks with no item of their own (fire, portals, wall signs…): a letter.
			String l = b.getName().getString().substring(0, 1);
			Draw.textCentered(g, font, l, x + CELL / 2, y + 6, 0xFFE6E6EE);
		} else g.item(icon, x + 2, y + 2);
		return over ? b.getName().getString() + " §8(" + BuiltInRegistries.BLOCK.getKey(b) + ")" : hover;
	}

	private Block at(double mx, double my) {
		int gx = gridX(), cols = cols();
		if (my >= RECENT_Y && my < RECENT_Y + CELL) {
			int i = (int) ((mx - gx) / CELL);
			List<Block> recent = lately;
			return mx >= gx && i < recent.size() && i < cols ? recent.get(i) : null;
		}
		if (my < GRID_Y || my >= height - 18 || mx < gx || mx >= gx + cols * CELL) return null;
		int i = (int) ((my - GRID_Y + scroll) / CELL) * cols + (int) ((mx - gx) / CELL);
		return i >= 0 && i < shown.size() ? shown.get(i) : null;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) return true;
		Block b = at(event.x(), event.y());
		if (b == null) return false;
		picked.accept(b);
		onClose();
		return true;
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		int rows = (shown.size() + cols() - 1) / cols();
		float max = Math.max(0, rows * CELL - (height - 18 - GRID_Y));
		scroll = Math.max(0, Math.min(max, scroll - (float) dy * CELL * 2));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == 256) {
			onClose();
			return true;
		}
		// Enter takes the first match.
		if ((event.key() == 257 || event.key() == 335) && !shown.isEmpty()) {
			picked.accept(shown.getFirst());
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
