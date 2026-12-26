package dev.zenith.ui;

import dev.zenith.Config;
import dev.zenith.Config.InventoryButton;
import dev.zenith.feature.CommandTools;
import dev.zenith.feature.item.InventoryButtons;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class InventoryButtonScreen extends PickerScreen {
	private record Icon(String id, ItemStack stack, String label, String search) {}
	private final List<Icon> icons = new ArrayList<>();
	private List<Icon> shown;
	private final Map<Integer, InventoryButton> layout = new LinkedHashMap<>(Config.get().inventoryButtons);
	private Map<Integer, InventoryButton> undo;
	private EditBox name, command, search, preset;
	private int selected, offset;
	private boolean presets, moving;
	private String tip;

	public InventoryButtonScreen(Screen parent) {
		super(Component.literal("Inventory Buttons"), parent);
		for (var item : BuiltInRegistries.ITEM) {
			if (item == Items.AIR) continue;
			String id = BuiltInRegistries.ITEM.getKey(item).toString();
			ItemStack stack = new ItemStack(item);
			String label = stack.getHoverName().getString();
			icons.add(new Icon(id, stack, label, normalized(label + " " + id)));
		}
		shown = icons;
		selected = layout.keySet().stream().filter(i -> i >= 0 && i < 18).min(Integer::compare).orElse(4);
	}

	private static String normalized(String s) {
		return s.toLowerCase(Locale.ROOT).replace("_", "").replace(" ", "");
	}

	@Override protected int panelWidth() { return Math.min(width - 6, 406); }
	private int side() { return left() + 198; }
	private int room() { return panelWidth() - 208; }
	private int columns() { return Math.max(1, (room() - 4) / 20); }

	private EditBox box(int x, int y, int w, String hint, int length) {
		var field = new EditBox(font, x, top() + y, w, 16, Component.literal(hint));
		field.setHint(Component.literal(hint));
		field.setMaxLength(length);
		return addRenderableWidget(field);
	}

	@Override protected void init() {
		String query = search == null ? "" : search.getValue();
		String savedName = preset == null ? "" : preset.getValue();
		name = box(left() + 11, 127, 172, "Button name", 36);
		command = box(left() + 11, 159, 172, "/command", 256);
		select(selected);
		name.setResponder(s -> edit(current().icon()));
		command.setResponder(s -> edit(current().icon()));
		search = box(side(), 30, room(), "Find item or block", 64);
		search.setResponder(s -> {
			String key = normalized(s);
			shown = icons.stream().filter(i -> i.search.contains(key)).toList();
			offset = 0;
		});
		search.setValue(query);
		preset = box(side(), 30, room(), "Preset name", 24);
		preset.setValue(savedName);
		mode(presets);
	}

	private void mode(boolean saved) {
		presets = preset.visible = saved;
		search.visible = !saved;
		offset = 0;
	}

	private InventoryButton current() {
		return layout.getOrDefault(selected, new InventoryButton("", "", "minecraft:paper"));
	}

	private boolean loading;
	private void select(int slot) {
		if (moving && slot != selected) {
			InventoryButton other = layout.put(slot, current());
			if (other == null) layout.remove(selected);
			else layout.put(selected, other);
		}
		moving = false;
		selected = slot;
		loading = true;
		name.setValue(current().name());
		command.setValue(current().command());
		loading = false;
	}

	private void edit(String id) {
		if (!loading) layout.put(selected, new InventoryButton(name.getValue(), command.getValue(), id));
	}

	private Map<Integer, InventoryButton> complete() {
		Map<Integer, InventoryButton> out = new LinkedHashMap<>();
		layout.forEach((i, b) -> {
			String cmd = CommandTools.clean(b.command());
			if (!cmd.isEmpty()) out.put(i, new InventoryButton(b.name().strip(), "/" + cmd, b.icon()));
		});
		return out;
	}

	private void load(Map<Integer, InventoryButton> buttons) {
		undo = new LinkedHashMap<>(layout);
		layout.clear();
		layout.putAll(buttons);
		moving = false;
		select(layout.keySet().stream().min(Integer::compare).orElse(4));
		mode(false);
	}

	@Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
		panel(g);
		tip = null;
		int x = left() + 11, y = top(), rx = side();
		button(g, left() + panelWidth() - 55, y + 6, 45, "Done", true, mx, my, this::onClose);
		button(g, rx, y + 6, 55, presets ? "Icons" : "Presets", presets, mx, my, () -> mode(!presets));
		if (undo != null) button(g, x + 125, y + 6, 46, "Undo", false, mx, my, () -> { load(undo); undo = null; });
		Draw.rect(g, rx - 8, y + 28, 1, H - 38, Theme.LINE);
		Draw.round(g, x, y + 51, 172, 30, 4, Theme.CARD);
		Draw.textCentered(g, font, moving ? "Pick a new slot" : "Your inventory", x + 86, y + 62, Theme.MUTED);
		for (int i = 0; i < 18; i++) {
			int sx = x + 1 + i % 9 * 19, sy = y + (i < 9 ? 29 : 85), slot = i;
			boolean over = Draw.inside(mx, my, sx, sy, 18, 18);
			Draw.round(g, sx, sy, 18, 18, 3, over ? Theme.FIELD_HOVER : Theme.FIELD);
			InventoryButton b = layout.get(i);
			if (b != null) g.item(InventoryButtons.icon(b.icon()), sx + 1, sy + 1);
			else Draw.textCentered(g, font, "+", sx + 9, sy + 5, Theme.MUTED);
			if (selected == i || over) Draw.roundOutline(g, sx, sy, 18, 18, 3, Theme.accent(sx, sy));
			if (over && b != null) tip = b.name() + "  §7" + b.command();
			press(sx, sy, 18, 18, () -> select(slot));
		}
		Draw.text(g, font, "Name", x, y + 115, Theme.MUTED);
		Draw.text(g, font, "Command", x, y + 148, Theme.MUTED);
		String cmd = CommandTools.expand(command.getValue());
		String hint = cmd.isEmpty() ? "Enter a command to save" : cmd.length() > 256 ? "Command too long" : "Runs /" + cmd;
		Draw.text(g, font, Draw.fit(font, hint, 172), x, y + 182, cmd.isEmpty() ? Theme.MUTED : cmd.length() > 256 ? 0xFFFF7777 : Theme.GOOD);
		button(g, x, y + 206, 83, moving ? "Cancel" : "Move", moving, mx, my, () -> moving = !moving && layout.containsKey(selected));
		button(g, x + 89, y + 206, 83, "Remove", false, mx, my, () -> { layout.remove(selected); select(selected); });
		if (presets) drawPresets(g, rx, y, mx, my);
		else drawIcons(g, rx, y, mx, my);
		super.extractRenderState(g, mx, my, partialTick);
		if (tip != null) g.setTooltipForNextFrame(font, Component.literal(tip), mx, my);
	}

	private void drawIcons(GuiGraphicsExtractor g, int x, int y, int mx, int my) {
		int cols = columns();
		for (int i = 0; i < cols * 8 && offset * cols + i < shown.size(); i++) {
			Icon icon = shown.get(offset * cols + i);
			int sx = x + i % cols * 20, sy = y + 52 + i / cols * 20;
			boolean over = Draw.inside(mx, my, sx, sy, 19, 19);
			Draw.round(g, sx, sy, 19, 19, 3, over ? Theme.FIELD_HOVER : Theme.FIELD);
			g.item(icon.stack, sx + 2, sy + 2);
			if (icon.id.equals(current().icon())) Draw.roundOutline(g, sx, sy, 19, 19, 3, Theme.accent(sx, sy));
			if (over) tip = icon.label;
			press(sx, sy, 19, 19, () -> edit(icon.id));
		}
		if (maxOffset() > 0) {
			int h = Math.max(8, 159 * 8 / (maxOffset() + 8));
			Draw.rect(g, x + room() - 2, y + 52 + offset * (159 - h) / maxOffset(), 2, h, Theme.MUTED);
		}
		Draw.text(g, font, shown.size() + " icons", x, y + 218, Theme.MUTED);
	}

	private void drawPresets(GuiGraphicsExtractor g, int x, int y, int mx, int my) {
		var saved = Config.get().buttonPresets;
		String key = preset.getValue().strip();
		button(g, x, y + 51, room(), saved.containsKey(key) ? "Update preset" : "Save layout", false, mx, my, () -> {
			if (!key.isEmpty() && !key.equalsIgnoreCase("Simple")) saved.put(key, complete());
		});
		button(g, x, y + 77, room(), "Simple", complete().equals(InventoryButtons.SIMPLE), mx, my, () -> load(InventoryButtons.SIMPLE));
		int row = 0;
		for (String label : saved.keySet().stream().skip(offset).limit(7).toList()) {
			int sy = y + 98 + row++ * 18;
			button(g, x, sy, room() - 21, label, false, mx, my, () -> {
				preset.setValue(label);
				load(saved.get(label));
			});
			button(g, x + room() - 18, sy, 18, "×", false, mx, my, () -> {
				saved.remove(label);
				offset = Math.min(offset, maxOffset());
			});
		}
	}

	private int maxOffset() {
		return Math.max(0, presets ? Config.get().buttonPresets.size() - 7 : (shown.size() + columns() - 1) / columns() - 8);
	}

	@Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		offset = Math.clamp(offset - (int) Math.signum(dy) * (presets ? 1 : 2), 0, maxOffset());
		return true;
	}

	@Override public void onClose() {
		Config.get().inventoryButtons = complete();
		super.onClose();
	}
}
