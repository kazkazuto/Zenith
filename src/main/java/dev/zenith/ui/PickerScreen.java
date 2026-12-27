package dev.zenith.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

/** One small panel of choices: buttons, color swatches and a hex box. Used by compact settings screens. */
public abstract class PickerScreen extends FrostedScreen {
	protected static final int W = 390, H = 236;
	private static final int[] PALETTE = {0xFFFFFF, 0xAAAAAA, 0xFF5555, 0xFF4D6D, 0xFF9F43, 0xFFC53D, 0xFFF36B, 0x7CFF8A,
			0x55FFAA, 0x55E6FF, 0x39C8FF, 0x4D6DFF, 0x8F7CFF, 0xC77DFF, 0xFF66C4, 0xFF9EBB};

	private record Press(int x, int y, int w, int h, Runnable run) {
	}

	private final Screen parent;
	private final List<Press> presses = new ArrayList<>();

	protected PickerScreen(Component title, Screen parent) {
		super(title);
		this.parent = parent;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	protected int left() {
		return (width - panelWidth()) / 2;
	}

	protected int panelWidth() {
		return W;
	}

	protected int top() {
		return (height - panelHeight()) / 2;
	}

	protected int panelHeight() { return H; }

	/** Dims the game, draws the panel and its title; clicks are collected afresh each frame. */
	protected void panel(GuiGraphicsExtractor g) {
		Theme.refresh();
		presses.clear();
		int x = left(), y = top();
		glassPanel(g,x,y,panelWidth(),panelHeight());
		Draw.rect(g,x+10,y+25,panelWidth()-20,1,0x28FFFFFF);
		Draw.text(g, font, title.getString(), x + 10, y + 10, Theme.TEXT);
	}

	protected void press(int x, int y, int w, int h, Runnable run) {
		presses.add(new Press(x, y, w, h, run));
	}

	protected void button(GuiGraphicsExtractor g, int x, int y, int w, String text, boolean on, int mouseX, int mouseY, Runnable run) {
		boolean over = Draw.inside(mouseX, mouseY, x, y, w, 15);
		int accent = FriendsScreen.accent(x,y);
		Draw.round(g, x, y, w, 15, 5, on ? Anim.withAlpha(accent,over ? .44f : .31f) : over ? 0x42FFFFFF : 0x1FFFFFFF);
		Draw.roundOutline(g,x,y,w,15,5,on ? Anim.withAlpha(accent,.8f) : 0x1DFFFFFF);
		Draw.textCentered(g, font, Draw.fit(font, text, w - 6), x + w / 2, y + 4, on || over ? 0xFFFFFFFF : 0xFFDFE5F3);
		press(x, y, w, 15, run);
	}

	/** Sixteen swatches, two rows of eight, 110 wide. */
	protected void swatches(GuiGraphicsExtractor g, int x, int y, int current, int mouseX, int mouseY, IntConsumer pick) {
		for (int i = 0; i < PALETTE.length; i++) {
			int rgb = PALETTE[i], cx = x + (i % 8) * 14, cy = y + (i / 8) * 14;
			Draw.round(g, cx, cy, 12, 12, 3, 0xFF000000 | rgb);
			if (rgb == (current & 0xFFFFFF) || Draw.inside(mouseX, mouseY, cx, cy, 12, 12))
				Draw.roundOutline(g, cx - 1, cy - 1, 14, 14, 3, Theme.TEXT);
			press(cx, cy, 12, 12, () -> pick.accept(rgb));
		}
	}

	/** A box for any color, as #RRGGBB. */
	protected EditBox hexBox(int x, int y, int rgb, IntConsumer pick) {
		EditBox box = glassField(x, y, 110, 14, Component.literal("Color"));
		box.setMaxLength(7);
		box.setValue(hex(rgb));
		box.setResponder(s -> {
			String digits = s.startsWith("#") ? s.substring(1) : s;
			if (digits.matches("[0-9a-fA-F]{6}")) pick.accept(Integer.parseInt(digits, 16));
		});
		return addRenderableWidget(box);
	}

	protected static String hex(int rgb) {
		return String.format(Locale.ROOT, "#%06X", rgb & 0xFFFFFF);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		for (Press p : presses) {
			if (!Draw.inside(event.x(), event.y(), p.x, p.y, p.w, p.h)) continue;
			setFocused(null);
			p.run.run();
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public void onClose() {
		Config_save();
		if (minecraft != null) minecraft.setScreen(parent);
	}

	private static void Config_save() {
		dev.zenith.Config.save();
	}
}
