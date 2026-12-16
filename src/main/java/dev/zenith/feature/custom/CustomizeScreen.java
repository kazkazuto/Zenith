package dev.zenith.feature.custom;

import dev.zenith.profile.ProfileItems;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Theme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Picks a skin, dye and glint for one item, with the item shown as it will look. */
final class CustomizeScreen extends Screen {
	private record Choice(String id, String name, ItemStack icon, int color) {
	}

	private record Button(int x, int y, int w, int h, Runnable press) {
	}

	private static final int W = 320, H = 224, CELL = 22;
	private static final String[] SYMBOLS = {"✪", "➊", "➋", "➌", "➍", "➎", "★", "☆", "✦", "✧", "❤", "☠", "⚔", "✿", "❁", "☘", "⚚", "✯", "♆", "☣", "❂", "✎", "❄", "☄", "♫", "✔", "✖", "»", "«", "•"};
	/** The name tab is up, in place of the skins or dyes. */
	private boolean naming;
	private EditBox nameBox;

	private final Screen parent;
	private final ItemStack item;
	private final String key;
	private final List<Button> buttons = new ArrayList<>();
	private final Map<String, ItemStack> icons = new HashMap<>();
	private EditBox search;
	/** DragSim's head and pack skins, read once per opening. */
	private final List<SkinData.Head> dragsim = SkinData.dragsim();
	private final List<SkinData.Colorway> pack = SkinData.packSkins();
	private boolean dyes;
	private int scroll, rows;

	CustomizeScreen(Screen parent, ItemStack item) {
		super(Component.literal("Customize item"));
		this.parent = parent;
		this.item = item;
		this.key = ItemCustomizer.key(item);
		// Something with no skins to pick from opens on its dyes.
		this.dyes = dyeable() && !ItemCustomizer.skull(item) && SkinData.colorways(ItemCustomizer.entry(item)).isEmpty();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	protected void init() {
		String old = search == null ? "" : search.getValue();
		search = new EditBox(font, left() + 100, top() + 30, W - 110, 16, Component.literal("Search"));
		search.setMaxLength(40);
		search.setValue(old);
		search.setHint(Component.literal(dyes ? "Search, or type #RRGGBB" : "Search skins"));
		search.setResponder(s -> scroll = 0);
		addRenderableWidget(search);
		ItemCustomizer.Style style = ItemCustomizer.style(key);
		nameBox = new EditBox(font, left() + 100, top() + 30, W - 110, 16, Component.literal("Name"));
		nameBox.setMaxLength(120);
		nameBox.setValue(style == null ? "" : style.name);
		nameBox.setHint(Component.literal("A new name, with & color codes"));
		nameBox.setResponder(s -> {
			ItemCustomizer.Style edited = ItemCustomizer.edit(key);
			if (edited.name.equals(s)) return;
			edited.name = s;
			ItemCustomizer.changed();
		});
		addRenderableWidget(nameBox);
		search.visible = !naming;
		nameBox.visible = naming;
	}

	private int left() {
		return (width - W) / 2;
	}

	private int top() {
		return (height - H) / 2;
	}

	private boolean dyeable() {
		return item.has(DataComponents.DYED_COLOR) || net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item.getItem()).getPath().startsWith("leather_");
	}

	private ItemStack head(SkinData.Head h) {
		return icons.computeIfAbsent(h.id(), k -> {
			ItemStack s = new ItemStack(Items.PLAYER_HEAD);
			ProfileItems.skin(s, h.textures().get(0));
			return s;
		});
	}

	private static String title(String path) {
		StringBuilder out = new StringBuilder();
		for (String word : path.split("_")) out.append(out.isEmpty() ? "" : " ").append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
		return out.toString();
	}

	private List<Choice> choices() {
		String q = search.getValue().trim().toLowerCase(Locale.ROOT);
		List<Choice> out = new ArrayList<>();
		if (dyes) {
			if (!dyeable()) return out;
			if (q.startsWith("#") && SkinData.hex(q) >= 0) out.add(new Choice(q, "Color " + q.toUpperCase(Locale.ROOT), null, SkinData.hex(q)));
			if ("rainbow".contains(q)) out.add(new Choice("rainbow", "Rainbow", null, ItemCustomizer.color("rainbow")));
			for (SkinData.Dye d : SkinData.dyes().values())
				if (d.name().toLowerCase(Locale.ROOT).contains(q)) out.add(new Choice(d.id(), d.name(), null, ItemCustomizer.color(d.id())));
			return out;
		}
		for (SkinData.Colorway c : SkinData.colorways(ItemCustomizer.entry(item))) {
			if (!c.name().toLowerCase(Locale.ROOT).contains(q)) continue;
			ItemStack icon = icons.computeIfAbsent(c.id(), k -> {
				ItemStack s = item.copy();
				// Without its data the icon keeps its own skin, whatever is picked for the item.
				s.remove(DataComponents.CUSTOM_DATA);
				s.set(DataComponents.ITEM_MODEL, net.minecraft.resources.Identifier.fromNamespaceAndPath("zenith_skins", c.model()));
				return s;
			});
			out.add(new Choice(c.id(), c.name(), icon, 0));
		}
		// The server pack's skins: the ones made for this item, and the rest once you search.
		String entry = ItemCustomizer.entry(item).toLowerCase(Locale.ROOT);
		for (SkinData.Colorway c : pack) {
			boolean fits = !entry.isEmpty() && c.model().endsWith(entry);
			if (!fits && (q.isEmpty() || !c.name().toLowerCase(Locale.ROOT).contains(q))) continue;
			if (fits && !c.name().toLowerCase(Locale.ROOT).contains(q)) continue;
			ItemStack icon = icons.computeIfAbsent(c.id(), k -> {
				ItemStack s = item.copy();
				s.remove(DataComponents.CUSTOM_DATA);
				s.set(DataComponents.ITEM_MODEL, net.minecraft.resources.Identifier.parse(c.model()));
				return s;
			});
			out.add(new Choice(c.id(), c.name(), icon, 0));
		}
		// The game's own weapons and tools: the ones of this item's kind first.
		String path = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item.getItem()).getPath();
		String kind = path.substring(path.lastIndexOf('_') + 1);
		List<Choice> plain = new ArrayList<>(), rest = new ArrayList<>();
		for (String vanilla : VanillaLooks.ITEMS) {
			String label = "Default " + title(vanilla);
			if (!label.toLowerCase(Locale.ROOT).contains(q)) continue;
			String id = "pack:zenith_skins:vanilla/" + vanilla;
			ItemStack icon = icons.computeIfAbsent(id, k -> {
				ItemStack s = item.copy();
				s.remove(DataComponents.CUSTOM_DATA);
				s.set(DataComponents.ITEM_MODEL, net.minecraft.resources.Identifier.fromNamespaceAndPath("zenith_skins", "vanilla/" + vanilla));
				return s;
			});
			(vanilla.endsWith(kind) ? plain : rest).add(new Choice(id, label, icon, 0));
		}
		out.addAll(plain);
		out.addAll(rest);
		if (ItemCustomizer.skull(item)) {
			// The skins made for this item first.
			String name = item.getHoverName().getString().toLowerCase(Locale.ROOT);
			List<Choice> others = new ArrayList<>();
			List<SkinData.Head> all = new ArrayList<>(dragsim);
			all.addAll(SkinData.heads().values());
			for (SkinData.Head h : all) {
				if (!h.name().toLowerCase(Locale.ROOT).contains(q) && !h.applies().toLowerCase(Locale.ROOT).contains(q)) continue;
				boolean fits = !h.applies().isEmpty() && name.contains(h.applies().toLowerCase(Locale.ROOT));
				(fits ? out : others).add(new Choice("head:" + h.id(), h.name(), null, 0));
			}
			out.addAll(others);
		}
		return out;
	}

	private void button(GuiGraphicsExtractor g, int x, int y, int w, String text, boolean on, int mouseX, int mouseY, Runnable press) {
		boolean over = Draw.inside(mouseX, mouseY, x, y, w, 16);
		Draw.round(g, x, y, w, 16, 5, over ? Theme.FIELD_HOVER : Theme.FIELD);
		if (on) Draw.roundOutline(g, x, y, w, 16, 5, Theme.accent(x, y));
		Draw.textCentered(g, font, text, x + w / 2, y + 4, on ? Theme.TEXT : Theme.MUTED);
		buttons.add(new Button(x, y, w, 16, press));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		Theme.refresh();
		buttons.clear();
		int x = left(), y = top();
		Draw.rect(g, 0, 0, width, height, 0x80000000);
		Draw.round(g, x, y, W, H, 8, Theme.PANEL);
		Draw.roundOutline(g, x, y, W, H, 8, Theme.accentSoft(x, y, 0.5f));
		Draw.text(g, font, Draw.fit(font, item.getHoverName().getString(), W - 20), x + 10, y + 10, Theme.TEXT);

		ItemCustomizer.Style style = ItemCustomizer.style(key);
		ItemStack shown = style == null ? item : ItemCustomizer.apply(item, style);
		Draw.round(g, x + 10, y + 30, 80, 80, 6, Theme.CARD);
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x + 26, y + 46);
		pose.scale(3f, 3f);
		g.item(shown, 0, 0);
		pose.popMatrix();

		button(g, x + 10, y + 116, 38, "Skins", !naming && !dyes, mouseX, mouseY, () -> tab(false));
		button(g, x + 52, y + 116, 38, "Dyes", !naming && dyes, mouseX, mouseY, () -> tab(true));
		int glint = style == null ? 0 : style.glint;
		button(g, x + 10, y + 138, 80, "Glint: " + (glint == 1 ? "on" : glint == 2 ? "off" : "normal"), glint != 0, mouseX, mouseY, () -> {
			ItemCustomizer.Style s = ItemCustomizer.edit(key);
			s.glint = (s.glint + 1) % 3;
			ItemCustomizer.changed();
		});
		button(g, x + 10, y + 160, 80, "Rename", naming, mouseX, mouseY, () -> {
			naming = true;
			search.visible = false;
			nameBox.visible = true;
			setFocused(nameBox);
		});
		button(g, x + 10, y + 178, 80, "Reset item", false, mouseX, mouseY, () -> {
			ItemCustomizer.reset(key);
			nameBox.setValue("");
		});
		button(g, x + 10, y + H - 26, 80, "Done", false, mouseX, mouseY, this::onClose);

		if (naming) {
			naming(g, x + 100, y + 52, mouseX, mouseY);
			super.extractRenderState(g, mouseX, mouseY, partialTick);
			return;
		}
		int gx = x + 100, gy = y + 52, cols = (W - 110) / CELL, visible = (H - 62 - 14) / CELL;
		List<Choice> choices = choices();
		rows = Math.max(0, (choices.size() + cols - 1) / cols - visible);
		scroll = Math.clamp(scroll, 0, rows);
		String tip = null;
		String picked = style == null ? "" : dyes ? style.dye : style.skin;
		if (choices.isEmpty()) {
			String why = !dyes ? "No skins for this item" : dyeable() ? "No dye by that name" : "Only leather armor can be dyed";
			Draw.textCentered(g, font, why, gx + (W - 110) / 2, gy + 40, Theme.MUTED);
		}
		for (int i = scroll * cols; i < Math.min(choices.size(), (scroll + visible) * cols); i++) {
			Choice c = choices.get(i);
			int cx = gx + (i % cols) * CELL, cy = gy + (i / cols - scroll) * CELL;
			boolean over = Draw.inside(mouseX, mouseY, cx, cy, CELL - 2, CELL - 2);
			Draw.round(g, cx, cy, CELL - 2, CELL - 2, 4, over ? Theme.FIELD_HOVER : Theme.FIELD);
			if (dyes) Draw.round(g, cx + 3, cy + 3, CELL - 8, CELL - 8, 3, 0xFF000000 | c.color());
			else g.item(c.icon() != null ? c.icon() : head(SkinData.head(c.id().substring(5))), cx + 2, cy + 2);
			if (c.id().equals(picked)) Draw.roundOutline(g, cx, cy, CELL - 2, CELL - 2, 4, Theme.accent(cx, cy));
			if (over) tip = c.name();
			buttons.add(new Button(cx, cy, CELL - 2, CELL - 2, () -> {
				ItemCustomizer.Style s = ItemCustomizer.edit(key);
				// Clicking the picked one again takes it off.
				if (dyes) s.dye = s.dye.equals(c.id()) ? "" : c.id();
				else s.skin = s.skin.equals(c.id()) ? "" : c.id();
				ItemCustomizer.changed();
			}));
		}
		Draw.text(g, font, tip != null ? tip : choices.size() + (dyes ? " dyes" : " skins") + (rows > 0 ? " · scroll for more" : ""), gx, y + H - 14, Theme.MUTED);
		super.extractRenderState(g, mouseX, mouseY, partialTick);
	}

	/** The name as it will read, the color codes and the symbols to click in. */
	private void naming(GuiGraphicsExtractor g, int x, int y, int mouseX, int mouseY) {
		String typed = nameBox.getValue();
		Component shown = typed.isEmpty() ? item.getHoverName() : ItemCustomizer.styledName(typed);
		ItemCustomizer.Style look = ItemCustomizer.style(key);
		boolean rainbow = look != null && look.rainbow;
		int speed = look == null || look.speed <= 0 ? 4 : look.speed;
		if (rainbow) shown = ItemCustomizer.rainbow(shown, speed);
		g.text(font, shown, x, y + 2, 0xFFFFFFFF);
		Draw.text(g, font, "Colors and styles", x, y + 18, Theme.MUTED);
		String codes = "0123456789abcdeflmnor";
		for (int i = 0; i < codes.length(); i++) {
			char code = codes.charAt(i);
			var format = net.minecraft.ChatFormatting.getByCode(code);
			int cx = x + (i % 11) * 19, cy = y + 30 + (i / 11) * 19;
			boolean over = Draw.inside(mouseX, mouseY, cx, cy, 17, 17);
			Draw.round(g, cx, cy, 17, 17, 3, over ? Theme.FIELD_HOVER : Theme.FIELD);
			if (format.isColor()) Draw.round(g, cx + 4, cy + 4, 9, 9, 2, 0xFF000000 | format.getColor());
			else g.text(font, Component.literal("§" + code + (code == 'r' ? "x" : "A")), cx + 6, cy + 5, 0xFFFFFFFF);
			buttons.add(new Button(cx, cy, 17, 17, () -> type("&" + code)));
		}
		// The last cell of the codes: rainbow, with its speed beside the heading while it's on.
		int rbx = x + 10 * 19, rby = y + 30 + 19;
		boolean overRainbow = Draw.inside(mouseX, mouseY, rbx, rby, 17, 17);
		Draw.round(g, rbx, rby, 17, 17, 3, overRainbow ? Theme.FIELD_HOVER : Theme.FIELD);
		for (int i = 0; i < 9; i++) g.fill(rbx + 4 + i, rby + 4, rbx + 5 + i, rby + 13, 0xFF000000 | net.minecraft.util.Mth.hsvToRgb(i / 9f, 0.8f, 1f));
		if (rainbow) Draw.roundOutline(g, rbx, rby, 17, 17, 3, Theme.accent(rbx, rby));
		buttons.add(new Button(rbx, rby, 17, 17, () -> {
			ItemCustomizer.Style s = ItemCustomizer.edit(key);
			s.rainbow = !s.rainbow;
			if (s.speed <= 0) s.speed = 4;
			ItemCustomizer.changed();
		}));
		sliderShown = rainbow;
		if (rainbow) {
			sliderX = x + 140;
			sliderY = y + 16;
			Draw.text(g, font, "Speed " + speed, sliderX - 46, y + 18, Theme.MUTED);
			Draw.round(g, sliderX, sliderY + 4, SLIDER, 4, 2, Theme.FIELD_HOVER);
			Draw.round(g, sliderX + (speed - 1) * (SLIDER - 6) / 9, sliderY + 1, 6, 10, 2, Theme.accent(sliderX, sliderY));
		}
		Draw.text(g, font, "Symbols", x, y + 72, Theme.MUTED);
		for (int i = 0; i < SYMBOLS.length; i++) {
			String symbol = SYMBOLS[i];
			int cx = x + (i % 10) * 21, cy = y + 84 + (i / 10) * 19;
			boolean over = Draw.inside(mouseX, mouseY, cx, cy, 19, 17);
			Draw.round(g, cx, cy, 19, 17, 3, over ? Theme.FIELD_HOVER : Theme.FIELD);
			Draw.textCentered(g, font, symbol, cx + 10, cy + 5, Theme.TEXT);
			buttons.add(new Button(cx, cy, 19, 17, () -> type(symbol)));
		}
		Draw.text(g, font, "&#ff8800 gives any color", x, y + 148, Theme.MUTED);
	}

	private static final int SLIDER = 70;
	private int sliderX, sliderY;
	private boolean sliderShown, sliding;

	private void slide(double mouseX) {
		ItemCustomizer.Style s = ItemCustomizer.edit(key);
		int speed = 1 + (int) Math.round(Math.clamp((mouseX - sliderX - 3) / (SLIDER - 6), 0, 1) * 9);
		if (s.speed == speed) return;
		s.speed = speed;
		ItemCustomizer.changed();
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (!sliding) return super.mouseDragged(event, dx, dy);
		slide(event.x());
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		sliding = false;
		return super.mouseReleased(event);
	}

	private void type(String text) {
		setFocused(nameBox);
		nameBox.insertText(text);
	}

	private void tab(boolean toDyes) {
		naming = false;
		search.visible = true;
		nameBox.visible = false;
		setFocused(null);
		dyes = toDyes;
		scroll = 0;
		search.setValue("");
		search.setHint(Component.literal(dyes ? "Search, or type #RRGGBB" : "Search skins"));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (naming && sliderShown && Draw.inside(event.x(), event.y(), sliderX - 2, sliderY - 2, SLIDER + 4, 16)) {
			sliding = true;
			slide(event.x());
			return true;
		}
		for (Button b : buttons) {
			if (!Draw.inside(event.x(), event.y(), b.x, b.y, b.w, b.h)) continue;
			b.press.run();
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		scroll = Math.clamp(scroll - (int) Math.signum(dy), 0, rows);
		return true;
	}

	@Override
	public void onClose() {
		if (minecraft != null) minecraft.setScreen(parent);
	}
}
