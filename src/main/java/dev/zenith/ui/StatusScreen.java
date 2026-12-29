package dev.zenith.ui;

import dev.zenith.Config;
import dev.zenith.feature.Heads;
import dev.zenith.feature.Status;
import dev.zenith.feature.Status.Preset;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/** Edit local drafts. Only Save changes which status other players will see. */
public final class StatusScreen extends Screen {
	private static final int LIMIT = 22;
	private static final int[][] PAIRS = {
			{0x69EEFF, 0xAF77FF}, {0xFF91BA, 0xFFCB92}, {0xFFC13B, 0xFFF3AF}, {0x63FFC3, 0x5FB9FF},
			{0xFFA54D, 0xFF496D}, {0xB091FF, 0xFF78D9}, {0xD9F6FF, 0x82AEFF}, {0xFFFFFF, 0xA1AEC4}
	};
	private static final String[] SYMBOLS = {"✦", "★", "♥", "⚡", "✿", "✔", "»", "•"};
	private record Hit(int x, int y, int w, int h, Runnable action) {}

	private final Screen parent;
	private final List<Preset> drafts = new ArrayList<>();
	private final List<Hit> hits = new ArrayList<>();
	private final TextField name = new TextField(16), words = new TextField(80);
	private final Anim anim = new Anim();
	private int selected, mx, my, x, y, w, h, side, listTop, listBottom, editTop, bottom, clipTop, clipBottom;
	private int listScroll, editScroll, contentHeight;
	private boolean visible, style, deleting, reveal;
	private TextField focus;
	private ColorPicker picker;
	private String tooltip, cachedText, expanded = "";
	private long nextRefresh;

	public StatusScreen(Screen parent) {
		super(Component.literal("Status"));
		this.parent = parent;
		Config c = Config.get();
		for (var p : c.statuses) drafts.add(p.copy());
		if (drafts.isEmpty()) drafts.addAll(Status.defaults());
		visible = c.statusOn;
		select(Math.clamp(c.statusPicked, 0, drafts.size() - 1));
	}

	private Preset picked() {
		return drafts.get(selected);
	}

	private void select(int index) {
		selected = index;
		name.set(picked().name);
		words.set(picked().text);
		focus = null;
		deleting = false;
		reveal = true;
	}

	private void save() {
		for (Preset p : drafts) {
			p.name = dev.zenith.core.Manners.tidyStatus(p.name);
			p.text = dev.zenith.core.Manners.tidyStatus(p.text);
		}
		Config c = Config.get();
		c.statuses = drafts;
		c.statusPicked = selected;
		c.statusOn = visible && picked().render(Status.fill(minecraft, picked().text)) != null;
		Status.refresh();
		Config.save();
		onClose();
	}

	@Override public boolean isPauseScreen() { return false; }
	@Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float tick) {}
	@Override public void onClose() { minecraft.setScreen(parent); }

	@Override
	public void removed() {
		FriendsScreen.unfrost();
		super.removed();
	}

	@Override
	protected void init() {
		picker = null;
		reveal = true;
	}

	private void clip(int top, int end) {
		clipTop = top;
		clipBottom = end;
	}

	private boolean over(int bx, int by, int bw, int bh) {
		return picker == null && my >= clipTop && my < clipBottom && Draw.inside(mx, my, bx, by, bw, bh);
	}

	private void hit(int bx, int by, int bw, int bh, Runnable action) {
		int t = Math.max(by, clipTop), end = Math.min(by + bh, clipBottom);
		if (end > t) hits.add(new Hit(bx, t, bw, end - t, action));
	}

	private void button(GuiGraphicsExtractor g, int bx, int by, int bw, String label, boolean active, Runnable action) {
		boolean hover = over(bx, by, bw, 18);
		int accent = FriendsScreen.accent(bx, by);
		boolean danger = label.equals("Delete") || label.equals("Confirm");
		int bg = active ? accent : danger ? 0x22FF6080 : 0x56060916;
		if (hover) bg = Anim.lerpColor(bg, 0xFFFFFFFF, .16f);
		Draw.round(g, bx, by, bw, 18, 5, bg);
		Draw.textCentered(g, font, Draw.fit(font, label, bw - 4), bx + bw / 2, by + 5,
				active ? 0xFF0B0D18 : danger ? 0xFFFF99AB : Theme.TEXT);
		hit(bx, by, bw, 18, action);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
		super.extractRenderState(g, mouseX, mouseY, tick);
		Theme.refresh();
		anim.frame();
		hits.clear();
		mx = mouseX;
		my = mouseY;
		tooltip = null;
		w = Math.min(558, width - 14);
		h = Math.min(350, height - 14);
		x = (width - w) / 2;
		y = (height - h) / 2;
		side = Math.clamp(w * 3 / 10, 100, 158);
		bottom = y + h - 10;
		clip(0, height);
		Draw.rect(g, 0, 0, width, height, 0x58030712);
		FriendsScreen.panel(g, x, y, w, h);
		Draw.textScaled(g, font, "Status", x + 12, y + 10, 1.35f, Theme.TEXT);
		int right = x + w - 10;
		button(g, right - 194, y + 6, 78, visible ? "Visible" : "Hidden", visible, () -> visible = !visible);
		if (over(right - 194, y + 6, 78, 18)) tooltip = "Visible shares your status and its live values with other Zenith users.";
		button(g, right - 112, y + 6, 54, "Cancel", false, this::onClose);
		button(g, right - 54, y + 6, 54, "Save", true, this::save);
		Draw.rect(g, x + side, y + 40, 1, h - 50, 0x20FFFFFF);
		presets(g, x + 10, side - 18);
		int rx = x + side + 10, rw = right - rx, ph = h < 303 ? 44 : 62;
		preview(g, rx, y + 39, rw, ph);
		int tabs = y + 46 + ph;
		button(g, rx, tabs, rw / 2 - 2, "Message", !style, () -> tab(false));
		button(g, rx + rw / 2 + 2, tabs, rw - rw / 2 - 2, "Style", style, () -> tab(true));
		editTop = tabs + 25;
		editScroll = Math.clamp(editScroll, 0, Math.max(0, contentHeight - (bottom - editTop)));
		int start = editTop - Math.round(anim.to("editor", editScroll, 22));
		clip(editTop, bottom);
		g.enableScissor(rx, editTop, right, bottom);
		contentHeight = (style ? style(g, rx, start, rw) : message(g, rx, start, rw)) - start;
		g.disableScissor();
		Scrollbar.draw(g, right + 3, editTop, bottom - editTop, contentHeight, editTop - start, v -> {editScroll=v; anim.set("editor",v);});
		if (picker != null) picker.drawEditable(g, font);
		else if (tooltip != null) MenuTooltip.panel(g, font, tooltip, mx, my, width, height);
	}

	private void tab(boolean next) {
		style = next;
		editScroll = 0;
		anim.set("editor", 0);
	}

	private void presets(GuiGraphicsExtractor g, int bx, int bw) {
		Draw.text(g, font, "Presets", bx + 2, y + 42, Theme.TEXT);
		Draw.textRight(g, font, drafts.size() + "/" + LIMIT, bx + bw - 2, y + 42, Theme.MUTED);
		listTop = y + 57;
		listBottom = bottom - 46;
		int view = listBottom - listTop, total = drafts.size() * 22;
		if (reveal) {
			listScroll = Math.clamp(listScroll, Math.max(0, (selected + 1) * 22 - view), selected * 22);
			anim.set("presets", listScroll);
			reveal = false;
		}
		listScroll = Math.clamp(listScroll, 0, Math.max(0, total - view));
		int offset = Math.round(anim.to("presets", listScroll, 22));
		clip(listTop, listBottom);
		g.enableScissor(bx, listTop, bx + bw, listBottom);
		for (int i = 0; i < drafts.size(); i++) {
			int by = listTop + i * 22 - offset;
			if (by + 20 <= listTop || by >= listBottom) continue;
			Preset p = drafts.get(i);
			int accent = FriendsScreen.accent(bx, by);
			boolean on = i == selected, hover = over(bx, by, bw, 20);
			Draw.round(g, bx, by, bw, 20, 5, on ? Anim.withAlpha(accent, .18f) : hover ? 0x20FFFFFF : 0x32040912);
			if (on) Draw.roundOutline(g, bx, by, bw, 20, 5, Anim.withAlpha(accent, .75f));
			int a = p.rainbow ? 0xFFFF6196 : 0xFF000000 | p.color;
			int b = p.rainbow ? 0xFF5CD8FF : p.solid ? a : 0xFF000000 | p.color2;
			FriendsScreen.gradient(g, bx + 6, by + 5, 10, 10, 3, a, b);
			String text = p.name.isBlank() ? "Untitled" : p.name;
			Draw.text(g, font, Draw.fit(font, text, bw - 27), bx + 22, by + 6, on ? Theme.TEXT : Theme.MUTED);
			if (hover && font.width(text) > bw - 27) tooltip = text;
			int idx = i;
			hit(bx, by, bw, 20, () -> select(idx));
		}
		g.disableScissor();
		clip(0, height);
		Scrollbar.draw(g, bx + bw + 3, listTop, view, total, offset, v -> {listScroll=v; anim.set("presets",v);});
		if (drafts.size() < LIMIT) {
			button(g, bx, bottom - 40, bw, "+ New", false, () -> {
				drafts.add(new Preset("Custom", "Hello!", 0x67E8F9, 0xA78BFA));
				select(drafts.size() - 1);
				tab(false);
				focus = name;
				name.selectAll();
			});
			button(g, bx, bottom - 18, bw / 2 - 2, "Copy", false, () -> {
				Preset p = picked().copy();
				p.name = Status.limit(p.name, 11) + " copy";
				drafts.add(selected + 1, p);
				select(selected + 1);
			});
		} else Draw.textCentered(g, font, "Limit reached", bx + bw / 2, bottom - 35, Theme.MUTED);
		if (drafts.size() > 1) {
			boolean confirm = deleting;
			int dw = drafts.size() < LIMIT ? (bw - 4) / 2 : bw;
			button(g, bx + bw - dw, bottom - 18, dw, deleting ? "Confirm" : "Delete", false, () -> {
				if (!confirm) deleting = true;
				else {
					drafts.remove(selected);
					select(Math.max(0, selected - 1));
				}
			});
		}
	}

	private void preview(GuiGraphicsExtractor g, int bx, int by, int bw, int bh) {
		Preset p = picked();
		long now = Util.getMillis();
		if (now >= nextRefresh || !p.text.equals(cachedText)) {
			cachedText = p.text;
			expanded = Status.fill(minecraft, p.text);
			nextRefresh = now + 500;
		}
		var shown = p.render(expanded);
		int a = p.rainbow ? 0xFFAD77FF : 0xFF000000 | p.color;
		int b = p.rainbow ? 0xFF68D5FF : p.solid ? a : 0xFF000000 | p.color2;
		FriendsScreen.gradient(g, bx, by, bw, bh, 7, Anim.lerpColor(0xFF060916, a, .15f), Anim.lerpColor(0xFF060916, b, .12f));
		Draw.roundOutline(g, bx, by, bw, bh, 7, 0x26FFFFFF);
		for (int i = 0; i < bw / 9; i++) {
			int edge = 6 + Math.floorMod(i * 0x9E3779B9, bw / 5);
			int sx = i % 2 == 0 ? bx + edge : bx + bw - edge;
			int sy = by + 5 + Math.floorMod(i * i * 1297 + 31 * i, bh - 10);
			float glow = .32f + .16f * (float) Math.sin(i * 8 + now * .002);
			Draw.rect(g, sx, sy, 1, 1, Anim.withAlpha(0xFFFFFFFF, glow));
		}
		int cx = bx + bw / 2, cy = by + bh / 2;
		if (shown != null) {
			Component text = shown.component();
			int length = Math.max(1, font.width(text));
			float scale = Math.min(bh > 50 ? 1.4f : 1.1f, (bw - 14f) / length);
			g.pose().pushMatrix();
			g.pose().translate(cx - length * scale / 2, cy - 14);
			g.pose().scale(scale, scale);
			g.text(font, text, 0, 0, 0xFFFFFFFF);
			g.pose().popMatrix();
			if (over(bx, by, bw, bh)) tooltip = shown.text();
		} else Draw.textCentered(g, font, "Empty status", cx, cy - 12, Theme.MUTED);
		String user = minecraft.getUser().getName();
		int ux = cx - (font.width(user) + 16) / 2;
		Heads.draw(g, user, ux, cy + 2, 12, FriendsScreen.cardColor());
		Draw.text(g, font, user, ux + 16, cy + 4, Theme.TEXT);
	}

	private int message(GuiGraphicsExtractor g, int bx, int by, int bw) {
		field(g, bx, by, bw, "Preset name", name);
		field(g, bx, by + 38, bw, "Status text", words);
		Draw.textRight(g, font, words.text().length() + "/80", bx + bw - 2, by + 40, Theme.MUTED);
		for (String line : Draw.wrap(font, dev.zenith.core.Manners.WARNING, bw - 2)) {
			Draw.text(g, font, line, bx + 1, by + 75, 0xFFFF99AB);
			by += 10;
		}
		by += 1;
		Draw.text(g, font, "Live values", bx + 1, by + 79, Theme.MUTED);
		int cols = bw >= 244 ? 4 : 3;
		for (int i = 0; i < Status.TOKENS.length; i++) {
			String[] token = Status.TOKENS[i];
			int tx = bx + i % cols * (bw + 4) / cols, ty = by + 92 + i / cols * 21;
			button(g, tx, ty, (bw + 4) / cols - 4, token[1], false, () -> insert(token[0]));
			if (over(tx, ty, (bw + 4) / cols - 4, 18)) tooltip = "Insert " + token[0] + " at the cursor";
		}
		int sy = by + 96 + (Status.TOKENS.length + cols - 1) / cols * 21;
		Draw.text(g, font, "Symbols", bx + 1, sy, Theme.MUTED);
		for (int i = 0; i < SYMBOLS.length; i++) {
			String symbol = SYMBOLS[i];
			int sx = bx + i * (bw + 3) / SYMBOLS.length;
			button(g, sx, sy + 13, (bw + 3) / SYMBOLS.length - 3, symbol, false, () -> insert(symbol));
		}
		String[] frame = Status.FRAMES[Math.clamp(picked().frame, 0, Status.FRAMES.length - 1)];
		boolean clipped = expanded.strip().length() + frame[0].length() + frame[1].length() > 64;
		String hint = clipped ? "Preview trimmed to 64 characters" : "Live values are shared when visible";
		Draw.text(g, font, Draw.fit(font, hint, bw - 2), bx + 1, sy + 39, clipped ? 0xFFFFC374 : Theme.MUTED);
		return sy + 50;
	}

	private void field(GuiGraphicsExtractor g, int bx, int by, int bw, String title, TextField field) {
		Draw.text(g, font, title, bx + 1, by + 2, Theme.MUTED);
		Draw.round(g, bx, by + 13, bw, 19, 5, 0x62060914);
		if (field == focus || over(bx, by + 13, bw, 19))
			Draw.roundOutline(g, bx, by + 13, bw, 19, 5, field == focus ? FriendsScreen.accent(bx, by) : 0x50FFFFFF);
		field.draw(g, font, bx, by + 15, bw, Theme.TEXT, field == focus);
		hit(bx, by + 13, bw, 19, () -> {
			focus = field;
			field.click(font, bx, bw, mx, TextField.shiftHeld());
		});
	}

	private void insert(String token) {
		focus = words;
		if (words.room() < token.length()) {
			Toasts.show("Make room for the full value", false);
			return;
		}
		words.type(token);
		picked().text = words.text();
		editScroll = 0;
	}

	private int style(GuiGraphicsExtractor g, int bx, int by, int bw) {
		Preset p = picked();
		Draw.text(g, font, "Text color", bx + 1, by + 2, Theme.MUTED);
		String[] modes = {"Solid", "Gradient", "Rainbow"};
		for (int i = 0; i < modes.length; i++) {
			int mode = i;
			button(g, bx + i * (bw + 4) / 3, by + 15, (bw + 4) / 3 - 4, modes[i], i == (p.rainbow ? 2 : p.solid ? 0 : 1), () -> {
				p.rainbow = mode == 2;
				p.solid = mode == 0;
			});
		}
		int cy = by + 40;
		if (p.rainbow) {
			Draw.textCentered(g, font, "Animated rainbow", bx + bw / 2, cy + 7, Theme.TEXT);
			for (int i = 0; i < bw; i += 2) {
				float hue = i / (float) bw - Util.getMillis() % 4000 / 4000f;
				Draw.rect(g, bx + i, cy + 23, 2, 4, java.awt.Color.HSBtoRGB(hue, .65f, 1f));
			}
			cy += 39;
		} else {
			int half = (bw - 30) / 2;
			color(g, bx, cy, p.solid ? bw : half, p.solid ? "Color" : "Start", p.color, rgb -> p.color = rgb);
			if (!p.solid) {
				color(g, bx + bw - half, cy, half, "End", p.color2, rgb -> p.color2 = rgb);
				button(g, bx + half + 4, cy + 2, 22, "↔", false, () -> {
					int tmp = p.color;
					p.color = p.color2;
					p.color2 = tmp;
				});
				if (over(bx + half + 4, cy + 2, 22, 18)) tooltip = "Swap colors";
			}
			cy += 30;
			for (int i = 0; i < PAIRS.length; i++) {
				int[] pair = PAIRS[i];
				int sx = bx + i * (bw + 3) / PAIRS.length, sw = (bw + 3) / PAIRS.length - 3;
				FriendsScreen.gradient(g, sx + 2, cy + 2, sw - 4, 16, 4, 0xFF000000 | pair[0], 0xFF000000 | pair[p.solid ? 0 : 1]);
				if (over(sx, cy, sw, 20) || p.color == pair[0] && (p.solid || p.color2 == pair[1]))
					Draw.roundOutline(g, sx, cy, sw, 20, 6, Theme.TEXT);
				hit(sx, cy, sw, 20, () -> {
					p.color = pair[0];
					if (!p.solid) p.color2 = pair[1];
				});
			}
			cy += 31;
		}
		Draw.text(g, font, "Frame", bx + 1, cy, Theme.MUTED);
		int cols = bw < 258 ? 3 : 6;
		for (int i = 0; i < Status.FRAMES.length; i++) {
			int frame = i;
			String[] ends = Status.FRAMES[i];
			button(g, bx + i % cols * (bw + 4) / cols, cy + 13 + i / cols * 22, (bw + 4) / cols - 4,
					i == 0 ? "None" : ends[0] + "A" + ends[1], i == p.frame, () -> p.frame = frame);
		}
		cy += 23 + 22 * (Status.FRAMES.length / cols);
		button(g, bx, cy, bw / 2 - 2, "Regular", !p.bold, () -> p.bold = false);
		button(g, bx + bw / 2 + 2, cy, bw / 2 - 2, "Bold", p.bold, () -> p.bold = true);
		return cy + 20;
	}

	private void color(GuiGraphicsExtractor g, int bx, int by, int bw, String label, int rgb, IntConsumer set) {
		Draw.round(g, bx, by, bw, 22, 5, 0x62060914);
		Draw.round(g, bx + 5, by + 5, 12, 12, 3, 0xFF000000 | rgb);
		if (bw > 104) Draw.text(g, font, label, bx + 22, by + 7, Theme.MUTED);
		Draw.textRight(g, font, ColorPicker.hex(rgb), bx + bw - 6, by + 7, Theme.TEXT);
		if (over(bx, by, bw, 22)) Draw.roundOutline(g, bx, by, bw, 22, 5, 0x60FFFFFF);
		hit(bx, by, bw, 22, () -> picker = new ColorPicker(label,
				Math.clamp(bx + bw / 2 - ColorPicker.WIDTH / 2, 4, width - ColorPicker.WIDTH - 4),
				Math.clamp(by - 20, 4, height - ColorPicker.HEIGHT - 4), rgb, v -> set.accept(v & 0xFFFFFF)));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
		if (picker != null) {
			if (picker.over(event.x(), event.y())) picker.clickEditable(font, event.x(), event.y());
			else picker = null;
			return true;
		}
		focus = null;
		if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return true;
		deleting = false;
		mx = (int) event.x();
		for (Hit hit : hits) if (Draw.inside(event.x(), event.y(), hit.x, hit.y, hit.w, hit.h)) {
			hit.action.run();
			return true;
		}
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (picker != null) picker.drag(event.x(), event.y());
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (picker != null) picker.release();
		return true;
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		if (picker != null) return true;
		if (mx < x + side) listScroll -= Math.round(dy * 22);
		else editScroll -= Math.round(dy * 28);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		if (picker != null) {
			if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER) picker = null;
			else picker.key(event);
			return true;
		}
		if (key == GLFW.GLFW_KEY_ESCAPE) {
			if (focus != null || deleting) {
				focus = null;
				deleting = false;
			} else onClose();
			return true;
		}
		if (key == GLFW.GLFW_KEY_TAB && !style) {
			focus = focus == name ? words : name;
			editScroll = 0;
			return true;
		}
		if (focus != null) {
			if (key == GLFW.GLFW_KEY_ENTER) focus = null;
			else if (focus.key(event)) changed();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (picker != null) picker.input(event.codepointAsString());
		else if (focus != null) {
			focus.type(event.codepointAsString());
			changed();
		}
		return true;
	}

	private void changed() {
		if (focus == name) picked().name = name.text();
		else picked().text = words.text();
	}
}
