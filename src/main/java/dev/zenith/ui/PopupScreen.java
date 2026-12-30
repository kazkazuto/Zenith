package dev.zenith.ui;

import dev.zenith.core.Features;
import dev.zenith.feature.PopupEditor;
import dev.zenith.feature.PopupEditor.Mode;
import dev.zenith.feature.PopupEditor.Rule;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import static dev.zenith.ui.Draw.*;

public final class PopupScreen extends FrostedScreen {
	private final Screen parent;
	private final PopupEditor store = PopupEditor.get();
	private record Hit(int x, int y, int w, Runnable run) {}
	private final List<Hit> hits = new ArrayList<>();
	private EditBox search, title, subtitle;
	private String selected = PopupEditor.COMPLETE;
	private int x, y, w, h, side, right, body, offset, limit, mx, my;
	private Rule draft;
	private boolean loading;
	private String tooltip;

	private PopupScreen(Screen parent) {
		super(Component.literal("Text Popups"));
		this.parent = parent;
	}

	public static void open() {
		Minecraft mc = Minecraft.getInstance();
		mc.setScreen(new PopupScreen(mc.screen));
	}

	@Override protected void init() {
		w = Math.min(544, width - 10);
		h = Math.min(300, height - 10);
		x = (width - w) / 2;
		y = (height - h) / 2;
		side = Math.clamp(w / 3, 90, 162);
		right = x + side + 14;
		body = w - side - 22;
		String filter = search == null ? "" : search.getValue();
		search = field(x + 8, y + 32, side - 4, "Search titles", 120);
		search.setValue(filter);
		search.setResponder(s -> offset = 0);
		title = field(right, y + h - 117, body, "Title", 100);
		subtitle = field(right, y + h - 82, body, "Subtitle", 160);
		title.setResponder(s -> edit());
		subtitle.setResponder(s -> edit());
		load(draft == null ? store.rule(selected) : draft);
	}

	private EditBox field(int x, int y, int w, String label, int length) {
		EditBox box = glassField(x, y, w, 17, Component.literal(label));
		box.setHint(Component.literal(label));
		box.setMaxLength(length);
		return addRenderableWidget(box);
	}

	private void load(Rule rule) {
		loading = true;
		draft = rule;
		title.setValue(rule.heading());
		subtitle.setValue(rule.detail());
		title.setHint(Component.literal(fit(font, PopupEditor.heading(selected, PopupEditor.DEFAULT, PopupEditor.phase(store.sample(selected))), body - 12)));
		subtitle.setHint(Component.literal(fit(font, store.sample(selected).isBlank() ? "Optional subtitle" : store.sample(selected), body - 12)));
		loading = false;
	}

	private void edit() {
		if (!loading) draft = new Rule(Mode.ZENITH, title.getValue(), subtitle.getValue(), draft.percent());
	}

	private void save() {
		if (draft != null && !draft.equals(store.rule(selected))) store.apply(selected, draft);
	}

	private void select(String name) {
		save();
		selected = name;
		load(store.rule(name));
	}

	private void resize(int step) {
		draft = new Rule(Mode.ZENITH, draft.heading(), draft.detail(), Math.clamp(draft.percent() + step, 50, 200));
	}

	@Override public boolean isPauseScreen() { return false; }
	@Override public void onClose() { minecraft.setScreen(parent); }
	@Override public void removed() {
		save();
		super.removed();
	}

	private void button(GuiGraphicsExtractor g, int x, int y, int w, String label, boolean active, String tip, Runnable action) {
		boolean hover = inside(mx, my, x, y, w, 17);
		round(g, x, y, w, 17, 5, active ? FriendsScreen.accent(x, y) : hover ? 0x45FFFFFF : 0x80091020);
		textCentered(g, font, fit(font, label, w - 5), x + w / 2, y + 5, active ? 0xFF101424 : Theme.TEXT);
		if (hover) tooltip = tip;
		hits.add(new Hit(x, y, w, action));
	}

	@Override public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
		Theme.refresh();
		mx = mouseX;
		my = mouseY;
		tooltip = null;
		hits.clear();
		glassPanel(g, x, y, w, h);
		button(g, x + 8, y + 7, 36, "Done", false, "Save edits and return", this::onClose);
		text(g, font, "Text Popups", x + 51, y + 12, Theme.TEXT);
		button(g, x + w - 157, y + 7, 84, store.enabled() ? "Scanner on" : "Scanner off", store.enabled(),
				"Save DragSim titles locally as you play. Turning this off keeps existing edits.", () -> {
					store.setEnabled(!store.enabled());
					Features.save();
				});
		button(g, x + w - 69, y + 7, 61, "Edit HUD", false, "Drag Text Popups to move it. Scroll to scale all banners.", () ->
				minecraft.setScreen(new HudEditorScreen(this)));
		rect(g, x + 8, y + 27, w - 16, 1, 0x30FFFFFF);
		rect(g, right - 6, y + 32, 1, h - 39, 0x30FFFFFF);
		String filter = search.getValue().strip().toLowerCase(Locale.ROOT);
		var names = store.titles().stream().filter(k -> k.toLowerCase(Locale.ROOT).contains(filter)).toList();
		int rows = (h - 60) / 20;
		limit = Math.max(0, names.size() - rows);
		offset = Math.clamp(offset, 0, limit);
		for (int i = offset; i < Math.min(offset + rows, names.size()); i++) {
			String key = names.get(i);
			button(g, x + 8, y + 54 + 20 * (i - offset), side - 8, key, selected.equals(key), key, () -> select(key));
		}
		if (names.isEmpty()) text(g, font, "No matches", x + 12, y + 59, Theme.MUTED);
		Scrollbar.draw(g, right - 12, y + 54, rows * 20, names.size() * 20, offset * 20, v -> offset = Math.round(v / 20f));
		int bottom = y + h;
		String original = store.sample(selected);
		boolean phase = PopupEditor.phase(original);
		boolean hidden = draft.mode() == Mode.HIDDEN;
		var mob = dev.zenith.feature.starfall.OrionMob.find(selected);
		boolean originalLook = mob == null && draft.mode() == Mode.DEFAULT && !phase && !selected.equals(PopupEditor.COMPLETE);
		String label = hidden ? "Hidden" : originalLook ? "Original · edit to restyle" : "Zenith preview";
		text(g, font, label, right, y + 35, Theme.MUTED);
		int space = h - 183;
		float zoom = space / 48f;
		var layout = StarfallArt.banner(font, PopupEditor.heading(selected, draft, phase), PopupEditor.hint(original, draft),
				phase, 1100, 3200, Math.min(zoom, draft.percent() / 100f), body - 2, mob);
		layout.paint().draw(g, right + (body - layout.size()[0]) / 2, y + 47 + (space - layout.size()[1]) / 2);
		text(g, font, "Title", right, bottom - 129, Theme.MUTED);
		text(g, font, "Subtitle", right, bottom - 94, Theme.MUTED);
		text(g, font, "Size", right, bottom - 52, Theme.MUTED);
		button(g, right + body - 93, bottom - 57, 22, "-", false, "Shrink this popup", () -> resize(-10));
		textCentered(g, font, draft.percent() + "%", right + body - 46, bottom - 52, Theme.TEXT);
		button(g, right + body - 22, bottom - 57, 22, "+", false, "Enlarge this popup", () -> resize(10));
		int part = (body - 8) / 3;
		button(g, right, bottom - 26, part, "Reset", false, "Restore the original settings for this title", () -> load(PopupEditor.DEFAULT));
		button(g, right + part + 4, bottom - 26, part, hidden ? "Show" : "Hide", hidden, "Toggle this popup", () ->
				load(new Rule(hidden ? Mode.ZENITH : Mode.HIDDEN, draft.heading(), draft.detail(), draft.percent())));
		button(g, right + 2 * part + 8, bottom - 26, part, "Zenith", !hidden && !originalLook,
				"Use the Zenith banner. Leave a field blank to keep its live text.", this::edit);
		super.extractRenderState(g, mouseX, mouseY, tick);
		if (tooltip != null) Draw.tooltip(g, font, tooltip, mx, my, width, height);
	}

	@Override public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
		if (super.mouseClicked(e, twice)) return true;
		for (Hit hit : hits) if (inside(e.x(), e.y(), hit.x, hit.y, hit.w, 17)) {
			hit.run.run();
			return true;
		}
		return false;
	}

	@Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		if (inside(mx, my, x, y + 50, side + 8, h - 50)) {
			offset = Math.clamp(offset - (int) Math.signum(dy), 0, limit);
			return true;
		}
		return super.mouseScrolled(mx, my, dx, dy);
	}
}
