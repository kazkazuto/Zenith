package dev.zenith.ui;

import dev.zenith.Config;
import dev.zenith.feature.Status;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Picking and editing your status: the presets on the left, the picked one's words and colors on the right. */
public final class StatusScreen extends PickerScreen {
	private static final int MOST = 22;
	private EditBox name, words, first, second;

	public StatusScreen(Screen parent) {
		super(Component.literal("Status"), parent);
	}

	private static Status.Preset picked() {
		return Status.picked();
	}

	@Override
	protected void init() {
		int x = left() + 148;
		Status.Preset p = picked();
		name = new EditBox(font, x, top() + 76, 90, 14, Component.literal("Name"));
		name.setMaxLength(16);
		addRenderableWidget(name);
		words = new EditBox(font, x, top() + 102, W - 158, 16, Component.literal("Status"));
		words.setMaxLength(80);
		addRenderableWidget(words);
		first = hexBox(x, top() + 198, p.color, rgb -> picked().color = rgb);
		second = hexBox(x + 120, top() + 198, p.color2, rgb -> picked().color2 = rgb);
		load();
		name.setResponder(s -> picked().name = s);
		words.setResponder(s -> {
			picked().text = s;
			Status.refresh();
		});
	}

	private void load() {
		Status.Preset p = picked();
		int a = p.color, b = p.color2;
		name.setValue(p.name);
		words.setValue(p.text);
		first.setValue(hex(a));
		second.setValue(hex(b));
		Status.refresh();
	}

	private void pick(int index) {
		Config.get().statusPicked = index;
		// The boxes still answer to the preset being left, so fill them without telling anyone.
		name.setResponder(null);
		words.setResponder(null);
		first.setResponder(null);
		second.setResponder(null);
		clearWidgets();
		init();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		panel(g);
		int x = left(), y = top(), rx = x + 148;
		Config c = Config.get();
		List<Status.Preset> all = c.statuses;
		Status.Preset p = picked();
		for (int i = 0; i < all.size(); i++) {
			int index = i;
			// Two narrow columns, so every preset is in sight without scrolling.
			button(g, x + 10 + (i % 2) * 64, y + 28 + (i / 2) * 17, 62, all.get(i).name, i == c.statusPicked, mouseX, mouseY, () -> pick(index));
		}
		if (all.size() < MOST) button(g, x + 10, y + H - 26, 62, "+ New", false, mouseX, mouseY, () -> {
			all.add(new Status.Preset("Mine", "Hello!", 0x67E8F9, 0xA78BFA));
			pick(all.size() - 1);
		});
		if (all.size() > 1) button(g, x + 74, y + H - 26, 62, "Delete", false, mouseX, mouseY, () -> {
			all.remove(p);
			pick(Math.max(0, c.statusPicked - 1));
		});

		// How it reads over your head.
		Draw.round(g, rx, y + 26, W - 158, 44, 6, Theme.CARD);
		Status.Shown shown = new Status.Shown(Status.fill(minecraft, p.text), p.color, p.color2, p.rainbow, p.bold).clean();
		int mid = rx + (W - 158) / 2;
		if (shown != null) {
			Component text = shown.component();
			g.text(font, text, mid - font.width(text) / 2, y + 36, 0xFFFFFFFF);
		}
		Draw.textCentered(g, font, minecraft.getUser().getName(), mid, y + 52, Theme.TEXT);
		button(g, rx + 96, y + 75, 66, c.statusOn ? "Showing" : "Hidden", c.statusOn, mouseX, mouseY, () -> {
			c.statusOn = !c.statusOn;
			Status.refresh();
		});
		button(g, rx + 166, y + 75, 66, "Done", false, mouseX, mouseY, this::onClose);

		Draw.text(g, font, "Add a live value", rx, y + 120, Theme.MUTED);
		for (int i = 0; i < Status.TOKENS.length; i++) {
			String[] token = Status.TOKENS[i];
			button(g, rx + (i % 4) * 59, y + 130 + (i / 4) * 16, 56, token[1], false, mouseX, mouseY, () -> {
				setFocused(words);
				words.insertText(token[0]);
			});
		}
		Draw.text(g, font, "Start color", rx, y + 163, Theme.MUTED);
		swatches(g, rx, y + 173, p.color, mouseX, mouseY, rgb -> {
			p.color = rgb;
			first.setValue(hex(rgb));
		});
		Draw.text(g, font, "End color", rx + 120, y + 163, Theme.MUTED);
		swatches(g, rx + 120, y + 173, p.color2, mouseX, mouseY, rgb -> {
			p.color2 = rgb;
			second.setValue(hex(rgb));
		});
		button(g, rx, y + H - 19, 112, "Rainbow: " + (p.rainbow ? "on" : "off"), p.rainbow, mouseX, mouseY, () -> {
			p.rainbow = !p.rainbow;
			Status.refresh();
		});
		button(g, rx + 120, y + H - 19, 112, "Bold: " + (p.bold ? "on" : "off"), p.bold, mouseX, mouseY, () -> {
			p.bold = !p.bold;
			Status.refresh();
		});
		super.extractRenderState(g, mouseX, mouseY, partialTick);
	}
}
