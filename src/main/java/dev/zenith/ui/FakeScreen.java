package dev.zenith.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.zenith.Config;
import dev.zenith.feature.FakeMessages;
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

/**
 * The /fake editor: type a line, colour it with the buttons, see it as it will look, and show it in your chat.
 * Lines can be saved as templates, each sendable with /fake template &lt;name&gt; or a key of its own.
 * Only you ever see these.
 */
public final class FakeScreen extends Screen {
	private record Hit(int x, int y, int w, int h, Runnable action) {
	}

	/** The colour and format buttons: code, label colour, and what each is. */
	private static final String[][] CODES = {
			{"0", "000000", "Black"}, {"1", "0000AA", "Dark blue"}, {"2", "00AA00", "Dark green"}, {"3", "00AAAA", "Dark aqua"},
			{"4", "AA0000", "Dark red"}, {"5", "AA00AA", "Purple"}, {"6", "FFAA00", "Gold"}, {"7", "AAAAAA", "Gray"},
			{"8", "555555", "Dark gray"}, {"9", "5555FF", "Blue"}, {"a", "55FF55", "Green"}, {"b", "55FFFF", "Aqua"},
			{"c", "FF5555", "Red"}, {"d", "FF55FF", "Pink"}, {"e", "FFFF55", "Yellow"}, {"f", "FFFFFF", "White"}
	};
	private static final String[][] FORMATS = {{"l", "§lB", "Bold"}, {"o", "§oI", "Italic"}, {"n", "§nU", "Underline"}, {"m", "§mS", "Strikethrough"}, {"r", "R", "Reset"}};

	private static String draft = "";

	private final Screen parent;
	private final Anim anim = new Anim();
	private final List<Hit> hits = new ArrayList<>();
	private String templateName = "";
	/** Which box has the keyboard: 0 the message, 1 the template name. */
	private int focus = 0;
	private Config.FakeTemplate bindingKey;
	private String tooltip;
	private int mouseX, mouseY;
	private float scroll;

	public FakeScreen(Screen parent) {
		super(Component.literal("Fake messages"));
		this.parent = parent;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		Config.save();
		if (minecraft != null) minecraft.setScreen(parent);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
		super.extractRenderState(g, mx, my, partialTick);
		anim.frame();
		hits.clear();
		tooltip = null;
		mouseX = mx;
		mouseY = my;
		Theme.refresh();

		int pw = Math.min(440, width - 20), ph = Math.min(330, height - 20);
		int px = (width - pw) / 2, py = (height - ph) / 2;
		Draw.rect(g, 0, 0, width, height, Theme.SCRIM);
		Draw.round(g, px, py, pw, ph, 8, Theme.PANEL);
		Draw.roundOutline(g, px, py, pw, ph, 8, 0x30FFFFFF);
		int x = px + 14, w = pw - 28, y = py + 12;
		Draw.textScaled(g, font, "Fake messages", x, y, 1.4f, Theme.TEXT);
		Draw.textRight(g, font, "Only you see these", x + w, y + 3, Theme.FAINT);
		y += 20;

		// The message box.
		y = box(g, x, y, w, draft, "Type a message… &c works for colors", focus == 0, () -> focus = 0);

		// Colour and format buttons.
		int bx = x;
		for (String[] c : CODES) {
			int col = 0xFF000000 | Integer.parseInt(c[1], 16);
			boolean over = Draw.inside(mx, my, bx, y, 14, 14);
			Draw.round(g, bx, y, 14, 14, 3, over ? 0xFFFFFFFF : 0x40FFFFFF);
			Draw.round(g, bx + 1, y + 1, 12, 12, 3, col);
			if (over) tooltip = c[2] + " (&" + c[0] + ")";
			hits.add(new Hit(bx, y, 14, 14, () -> insert("&" + c[0])));
			bx += 16;
		}
		bx += 6;
		for (String[] f : FORMATS) {
			boolean over = Draw.inside(mx, my, bx, y, 16, 14);
			Draw.round(g, bx, y, 16, 14, 3, over ? Theme.FIELD_HOVER : Theme.FIELD);
			Draw.textCentered(g, font, f[1], bx + 8, y + 3, Theme.TEXT);
			if (over) tooltip = f[2] + " (&" + f[0] + ")";
			hits.add(new Hit(bx, y, 16, 14, () -> insert("&" + f[0])));
			bx += 18;
		}
		y += 20;

		// Preview, as it will look in chat.
		Draw.round(g, x, y, w, 20, 5, 0xC0000000);
		Draw.text(g, font, Draw.fit(font, draft.isEmpty() ? "§8Preview" : FakeMessages.colour(draft), w - 12), x + 6, y + 6, 0xFFFFFFFF);
		y += 26;

		int half = (w - 6) / 2;
		button(g, x, y, half, "Show in chat", !draft.isBlank(), () -> {
			FakeMessages.show(draft);
			onClose();
		});
		button(g, x + half + 6, y, half, "Clear", !draft.isEmpty(), () -> draft = "");
		y += 24;

		// Saving a template.
		Draw.text(g, font, "SAVE AS TEMPLATE", x + 2, y, Theme.FAINT);
		y += 12;
		int nameW = w - 96;
		box(g, x, y, nameW, templateName, "Template name…", focus == 1, () -> focus = 1);
		button(g, x + nameW + 6, y, 90, "Save", !templateName.isBlank() && !draft.isBlank(), this::save);
		y += 26;

		// Templates.
		Draw.text(g, font, "TEMPLATES · /fake template <name>", x + 2, y, Theme.FAINT);
		y += 12;
		int top = y, bottom = py + ph - 10;
		List<Config.FakeTemplate> list = Config.get().fakeTemplates;
		if (list.isEmpty()) {
			Draw.text(g, font, "None yet: write a message above, name it and press Save.", x + 2, y + 4, Theme.MUTED);
			if (tooltip != null) Draw.tooltip(g, font, tooltip, mx, my, width, height);
			return;
		}
		int rowH = 24, total = list.size() * (rowH + 4);
		scroll = Math.clamp(scroll, 0, Math.max(0, total - (bottom - top)));
		g.enableScissor(px, top, px + pw, bottom);
		int ry = top - Math.round(scroll);
		for (Config.FakeTemplate t : new ArrayList<>(list)) {
			if (ry + rowH > top - rowH && ry < bottom) templateRow(g, x, ry, w, rowH, t, top, bottom);
			ry += rowH + 4;
		}
		g.disableScissor();
		if (tooltip != null) Draw.tooltip(g, font, tooltip, mx, my, width, height);
	}

	private void templateRow(GuiGraphicsExtractor g, int x, int y, int w, int h, Config.FakeTemplate t, int top, int bottom) {
		boolean inView = mouseY >= top && mouseY < bottom;
		Draw.round(g, x, y, w, h, 5, Theme.CARD);
		Draw.text(g, font, Draw.fit(font, t.name, 70), x + 8, y + 8, Theme.TEXT);
		int keyW = 64, sendW = 44, delW = 18;
		int right = x + w - 6;
		int delX = right - delW, keyX = delX - 4 - keyW, sendX = keyX - 4 - sendW;
		Draw.text(g, font, Draw.fit(font, FakeMessages.colour(t.text), sendX - x - 90), x + 84, y + 8, 0xFFFFFFFF);
		if (inView) {
			button(g, sendX, y + 4, sendW, "Show", true, () -> {
				FakeMessages.show(t.text);
				onClose();
			});
			boolean binding = bindingKey == t;
			String keyName = binding ? "Press…" : t.key < 0 ? "Set key" : dev.zenith.Keys.savedName(t.key);
			button(g, keyX, y + 4, keyW, keyName, true, () -> bindingKey = binding ? null : t);
			boolean overDel = Draw.inside(mouseX, mouseY, delX, y + 4, delW, 16);
			Draw.round(g, delX, y + 4, delW, 16, 4, overDel ? 0x40F87171 : Theme.FIELD);
			Draw.textCentered(g, font, "×", delX + delW / 2, y + 8, overDel ? Theme.BAD : Theme.MUTED);
			hits.add(new Hit(delX, y + 4, delW, 16, () -> {
				Config.get().fakeTemplates.remove(t);
				Config.save();
			}));
		}
	}

	private int box(GuiGraphicsExtractor g, int x, int y, int w, String value, String hint, boolean focused, Runnable focusIt) {
		boolean over = Draw.inside(mouseX, mouseY, x, y, w, 18);
		Draw.round(g, x, y, w, 18, 5, over || focused ? Theme.FIELD_HOVER : Theme.FIELD);
		if (focused) Draw.roundOutline(g, x, y, w, 18, 5, Theme.accent(x, y));
		if (value.isEmpty() && !focused) {
			Draw.text(g, font, hint, x + 7, y + 5, Theme.FAINT);
		} else {
			String shown = value;
			while (font.width(shown) > w - 16 && !shown.isEmpty()) shown = shown.substring(1);
			Draw.text(g, font, shown, x + 7, y + 5, Theme.TEXT);
			if (focused && Util.getMillis() / 500 % 2 == 0) Draw.rect(g, x + 8 + font.width(shown), y + 4, 1, 10, Theme.TEXT);
		}
		hits.add(new Hit(x, y, w, 18, focusIt));
		return y + 24;
	}

	private void button(GuiGraphicsExtractor g, int x, int y, int w, String label, boolean enabled, Runnable action) {
		boolean over = enabled && Draw.inside(mouseX, mouseY, x, y, w, 16);
		int base = Theme.accent(x, y);
		Draw.round(g, x, y, w, 16, 5, !enabled ? Theme.OFF : over ? Anim.lerpColor(base, 0xFFFFFFFF, 0.25f) : base);
		Draw.textCentered(g, font, Draw.fit(font, label, w - 6), x + w / 2, y + 4, enabled ? 0xFFFFFFFF : Theme.FAINT);
		if (enabled) hits.add(new Hit(x, y, w, 16, action));
	}

	private void insert(String code) {
		if (draft.length() + code.length() <= 256) draft += code;
		focus = 0;
	}

	private void save() {
		String name = templateName.trim();
		Config.FakeTemplate t = FakeMessages.template(name);
		if (t == null) Config.get().fakeTemplates.add(new Config.FakeTemplate(name, draft));
		else t.text = draft;
		templateName = "";
		Config.save();
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (bindingKey != null) {
			bindingKey.key = dev.zenith.Keys.combo(dev.zenith.Keys.MOUSE_BASE + event.button(), event.modifiers());
			bindingKey = null;
			Config.save();
			return true;
		}
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit h = hits.get(i);
			if (Draw.inside(event.x(), event.y(), h.x, h.y, h.w, h.h)) {
				h.action.run();
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		scroll -= (float) dy * 20;
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		if (bindingKey != null) {
			// A modifier alone waits for the key that goes with it.
			if (dev.zenith.Keys.isModifier(key)) return true;
			bindingKey.key = key == GLFW.GLFW_KEY_ESCAPE ? -1 : dev.zenith.Keys.combo(key, event.modifiers());
			bindingKey = null;
			Config.save();
			return true;
		}
		if (key == GLFW.GLFW_KEY_BACKSPACE) {
			if (focus == 0 && !draft.isEmpty()) draft = draft.substring(0, draft.length() - 1);
			if (focus == 1 && !templateName.isEmpty()) templateName = templateName.substring(0, templateName.length() - 1);
			return true;
		}
		if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
			if (focus == 1) save();
			else if (!draft.isBlank()) {
				FakeMessages.show(draft);
				onClose();
			}
			return true;
		}
		if (key == GLFW.GLFW_KEY_TAB) {
			focus = 1 - focus;
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean keyReleased(KeyEvent event) {
		if (bindingKey != null && dev.zenith.Keys.isModifier(event.key())) {
			bindingKey.key = event.key();
			bindingKey = null;
			Config.save();
			return true;
		}
		return super.keyReleased(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		String typed = event.codepointAsString();
		if (typed.indexOf('§') >= 0 || typed.codePointAt(0) < 32) return true;
		if (focus == 0 && draft.length() < 256) draft += typed;
		if (focus == 1 && templateName.length() < 24) templateName += typed;
		return true;
	}
}
