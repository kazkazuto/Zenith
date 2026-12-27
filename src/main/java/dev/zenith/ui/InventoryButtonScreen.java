package dev.zenith.ui;

import dev.zenith.Config;
import dev.zenith.Config.InventoryButton;
import dev.zenith.feature.CommandTools;
import dev.zenith.feature.item.InventoryButtons;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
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
	private boolean presets, moving, pressed, dragging;
	private double downX, downY;
	private Map<Integer, InventoryButton> hovering;
	private final Cell[] cells = new Cell[InventoryButtons.COUNT];
	private record Cell(int x, int y, int w, int h) {
		boolean contains(double mx, double my) { return Draw.inside(mx,my,x,y,w,h); }
	}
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
		selected = layout.keySet().stream().filter(i -> i >= 0 && i < InventoryButtons.COUNT).min(Integer::compare).orElse(4);
	}

	private static String normalized(String s) {
		return s.toLowerCase(Locale.ROOT).replace("_", "").replace(" ", "");
	}

	@Override protected int panelWidth() { return Math.min(width - 8, 580); }
	@Override protected int panelHeight() { return Math.min(height - 8, 338); }
	private int side() { return left() + Math.round(panelWidth() * .55f); }
	private int room() { return left() + panelWidth() - side() - 11; }
	private int columns() { return Math.max(1, (room() - 5) / 21); }
	private int rows() { return Math.max(1, (panelHeight() - 166) / 21); }
	private int presetRows() { return Math.max(1, (panelHeight() - 103) / 20); }

	private EditBox box(int x, int y, int w, String hint, int length) {
		var field = glassField(x, top() + y, w, 18, Component.literal(hint));
		field.setHint(Component.literal(hint));
		field.setMaxLength(length);
		return addRenderableWidget(field);
	}

	@Override protected void init() {
		String query = search == null ? "" : search.getValue();
		String savedName = preset == null ? "" : preset.getValue();
		name = box(side(), 46, room(), "Optional label", 36);
		command = box(side(), 81, room(), "/command", 256);
		select(selected);
		name.setResponder(s -> edit(current().icon()));
		command.setResponder(s -> edit(current().icon()));
		search = box(side(), 134, room(), "Find item or block", 64);
		search.setResponder(s -> {
			String key = normalized(s);
			shown = icons.stream().filter(i -> i.search.contains(key)).toList();
			offset = 0;
		});
		search.setValue(query);
		preset = box(side(), 46, room(), "Preset name", 24);
		preset.setValue(savedName);
		mode(presets);
	}

	private void mode(boolean saved) {
		presets = preset.visible = saved;
		name.visible = command.visible = search.visible = !saved;
		setFocused(null);
		pressed = dragging = moving = false;
		offset = 0;
	}

	private InventoryButton current() {
		return layout.getOrDefault(selected, new InventoryButton("", "", "minecraft:paper"));
	}

	private boolean loading;
	private void select(int slot) {
		if (moving && slot != selected) {
			undo = new LinkedHashMap<>(layout);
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

	private int cellAt(double x, double y) {
		for (int i=0; i<cells.length; i++) if (cells[i] != null && cells[i].contains(x,y)) return i;
		return -1;
	}

	@Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
		int slot = cellAt(event.x(), event.y());
		if (slot < 0 || event.button() != 0) return super.mouseClicked(event, twice);
		setFocused(null);
		pressed = !moving && layout.containsKey(slot);
		downX = event.x();
		downY = event.y();
		select(slot);
		return true;
	}

	@Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (!pressed || event.button() != 0) return super.mouseDragged(event, dx, dy);
		if (Math.hypot(event.x()-downX, event.y()-downY) >= 3) dragging = true;
		return true;
	}

	@Override public boolean mouseReleased(MouseButtonEvent event) {
		if (!pressed || event.button() != 0) return super.mouseReleased(event);
		int slot = cellAt(event.x(),event.y());
		if (dragging && slot >= 0 && slot != selected) {
			moving = true;
			select(slot);
		}
		pressed = dragging = false;
		return true;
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
		int x = left(), y = top(), rx = side(), end = x + panelWidth();
		button(g, end-56, y+6, 46, "Done", true, mx, my, this::onClose);
		button(g, end-121, y+6, 60, presets ? "Edit" : "Presets", presets, mx, my, () -> mode(!presets));
		if (undo != null) button(g, end-169, y+6, 43, "Undo", false, mx, my, () -> { load(undo); undo = null; });
		Draw.rect(g, rx-8, y+34, 1, panelHeight()-44, 0x28FFFFFF);
		hovering = null;
		if (presets) drawPresets(g, rx, y, mx, my);
		preview(g, mx, my);
		int footer = y + panelHeight() - 23;
		String label = hovering != null ? "Preset preview" : moving || dragging ? "Pick a slot" : InventoryButtons.position(selected);
		Draw.text(g, font, Draw.fit(font, label, rx-x-128), x+10, footer+4, 0xFFD9E4FF);
		button(g, rx-113, footer, 45, moving ? "Cancel" : "Move", moving, mx, my, () -> moving = !moving && layout.containsKey(selected));
		button(g, rx-64, footer, 50, "Remove", false, mx, my, () -> {
			if (layout.containsKey(selected)) undo = new LinkedHashMap<>(layout);
			layout.remove(selected);
			select(selected);
		});
		if (!presets) {
			Draw.text(g, font, "Button name", rx, y+34, Theme.TEXT);
			Draw.text(g, font, "Command", rx, y+69, Theme.TEXT);
			String cmd = CommandTools.expand(command.getValue());
			String hint = cmd.isEmpty() ? "Enter a command to save" : cmd.length() > 256 ? "Command too long" : "Runs /" + cmd;
			Draw.text(g, font, Draw.fit(font, hint, room()), rx, y+104, cmd.isEmpty() ? 0xFFBAC5DF : cmd.length() > 256 ? 0xFFFF7777 : Theme.GOOD);
			drawIcons(g, rx, y, mx, my);
		}
		super.extractRenderState(g, mx, my, partialTick);
		if (dragging) {
			g.nextStratum();
			Draw.round(g,mx-10,my-10,20,20,4,0xED111B31);
			Draw.roundOutline(g,mx-10,my-10,20,20,4,FriendsScreen.accent(mx,my));
			g.item(InventoryButtons.icon(current().icon()),mx-8,my-8);
			int target = cellAt(mx,my);
			String action = target < 0 || selected == target ? "Cancel" : layout.containsKey(target) ? "Swap" : "Move";
			MenuTooltip.panel(g,font,action,mx+4,my-3,width,height);
		} else if (tip != null) MenuTooltip.panel(g, font, tip, mx, my, width, height);
	}

	private void preview(GuiGraphicsExtractor g, int mx, int my) {
		int width = side() - left() - 8;
		float scale = Math.min((width-12)/224f, (panelHeight()-58)/210f);
		float ox = left() + width/2f - 88*scale, oy = top() + panelHeight()/2f + 2 - 83*scale;
		g.pose().pushMatrix();
		g.pose().translate(ox, oy);
		g.pose().scale(scale, scale);
		Draw.round(g, 0, 0, 176, 166, 7, 0x75080F20);
		Draw.roundOutline(g, 0, 0, 176, 166, 7, 0x3DDAE8FF);
		Draw.round(g, 26, 7, 49, 72, 4, 0x1CDAE8FF);
		var player = minecraft.player;
		if (player != null) {
			var menu = player.inventoryMenu;
			for (int i = 5; i < menu.slots.size(); i++) {
				var slot = menu.getSlot(i);
				Draw.round(g, slot.x, slot.y, 16, 16, 3, 0x20DAE8FF);
				var stack = slot.getItem();
				if (stack.isEmpty()) continue;
				g.item(stack, slot.x, slot.y);
				g.itemDecorations(font, stack, slot.x, slot.y);
				if (Draw.inside((mx-ox)/scale, (my-oy)/scale, slot.x, slot.y, 16, 16)) tip = stack.getHoverName().getString();
			}
		}
		for (int slot = 0; slot < InventoryButtons.COUNT; slot++) {
			int sx = InventoryButtons.dx(slot), sy = InventoryButtons.dy(slot);
			int x = Math.round(ox+sx*scale), y = Math.round(oy+sy*scale);
			int tile = InventoryButtons.height(slot);
			int w = Math.round(ox+(sx+18)*scale)-x, h = Math.round(oy+(sy+tile)*scale)-y;
			cells[slot] = new Cell(x,y,w,h);
			boolean over = cells[slot].contains(mx,my), on = hovering == null && selected == slot;
			int accent = FriendsScreen.accent(x,y);
			var b = (hovering == null ? layout : hovering).get(slot);
			Draw.round(g,sx,sy,18,tile,3,on || over ? Anim.withAlpha(accent,.36f) : b == null ? 0x3826375D : 0x990B1527);
			Draw.roundOutline(g,sx,sy,18,tile,3,on || over ? accent : 0x48BED9FF);
			if (b != null && !(dragging && on)) g.item(InventoryButtons.icon(b.icon()),sx+1,sy+(tile-16)/2);
			else Draw.textCentered(g,font,"+",sx+9,sy+tile/2-4,over || on ? 0xFFFFFFFF : 0xFF98AACA);
			if (over) tip = b == null ? InventoryButtons.position(slot) : (b.name()+"\n"+b.command()).strip()+"\nDrag to move";

		}
		g.pose().popMatrix();
		if (player != null) InventoryScreen.extractEntityInInventoryFollowsMouse(g,
				Math.round(ox+26*scale), Math.round(oy+8*scale), Math.round(ox+75*scale), Math.round(oy+78*scale),
				Math.round(30*scale), .0625f, mx, my, player);
	}

	private void drawIcons(GuiGraphicsExtractor g, int x, int y, int mx, int my) {
		Draw.text(g, font, "Icon", x, y+121, Theme.TEXT);
		String count = shown.size() + " results";
		Draw.text(g, font, count, x+room()-font.width(count), y+121, 0xFFBAC5DF);
		int cols = columns();
		for (int i = 0; i < cols * rows() && offset * cols + i < shown.size(); i++) {
			Icon icon = shown.get(offset * cols + i);
			int sx = x + i % cols * (room()-5) / cols, sy = y + 158 + i / cols * 21;
			boolean over = Draw.inside(mx, my, sx, sy, 19, 19);
			Draw.round(g, sx, sy, 19, 19, 3, over ? 0x45FFFFFF : 0x1AFFFFFF);
			g.item(icon.stack, sx + 2, sy + 2);
			if (icon.id.equals(current().icon())) Draw.roundOutline(g, sx, sy, 19, 19, 3, FriendsScreen.accent(sx, sy));
			if (over) tip = icon.label;
			press(sx, sy, 19, 19, () -> edit(icon.id));
		}
		if (maxOffset() > 0) {
			int track = rows()*21-2;
			int h = Math.max(8, track * rows() / (maxOffset() + rows()));
			Draw.round(g, x + room() - 3, y + 158 + offset * (track - h) / maxOffset(), 3, h, 1, 0xAFC1D5FF);
		}
	}

	private void drawPresets(GuiGraphicsExtractor g, int x, int y, int mx, int my) {
		var saved = Config.get().buttonPresets;
		String key = preset.getValue().strip();
		Draw.text(g, font, "Save current layout", x, y+34, Theme.TEXT);
		button(g, x, y + 70, room(), saved.containsKey(key) ? "Update preset" : "Save layout", false, mx, my, () -> {
			if (!key.isEmpty()) {
				saved.put(key, complete());
				offset = Math.clamp(InventoryButtons.PRESETS.size()+new ArrayList<>(saved.keySet()).indexOf(key)-presetRows()+1,0,maxOffset());
			}
		});
		Draw.rect(g, x, y + 91, room(), 1, 0x28FFFFFF);
		var defaults = InventoryButtons.PRESETS;
		var names = new ArrayList<>(saved.keySet());
		var active = complete();
		for (int row=0; row<presetRows(); row++) {
			int i = offset + row, sy = y+99+row*20;
			boolean builtIn = i < defaults.size();
			if (i >= defaults.size()+names.size()) break;
			String label = builtIn ? defaults.get(i).name() : names.get(i-defaults.size());
			var buttons = builtIn ? defaults.get(i).buttons() : saved.get(label);
			int w = room() - (builtIn ? 0 : 21);
			if (!dragging && Draw.inside(mx,my,x,sy,w,15)) hovering = buttons;
			button(g, x, sy, w, label+"  ·  "+buttons.size(), active.equals(buttons), mx, my, () -> {
				if (!builtIn) preset.setValue(label);
				load(buttons);
			});
			if (!builtIn) button(g, x + room() - 18, sy, 18, "×", false, mx, my, () -> {
				saved.remove(label);
				offset = Math.min(offset, maxOffset());
			});
		}
		if (maxOffset() > 0) {
			int track = presetRows()*20-5;
			int h = Math.max(8, track * presetRows() / (maxOffset()+presetRows()));
			Draw.rect(g, x+room()+3, y+99+offset*(track-h)/maxOffset(), 2, h, 0xAFC1D5FF);
		}
	}

	private int maxOffset() {
		return Math.max(0, presets ? InventoryButtons.PRESETS.size() + Config.get().buttonPresets.size() - presetRows() : (shown.size() + columns() - 1) / columns() - rows());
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
