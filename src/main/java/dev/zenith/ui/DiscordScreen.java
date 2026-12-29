package dev.zenith.ui;

import dev.zenith.Config;
import dev.zenith.feature.DiscordPresence;
import dev.zenith.feature.Status;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/** The Discord activity: what its two lines say, its pictures and buttons, and how it will look. */
public final class DiscordScreen extends PickerScreen {
	private static final String[][] PRESETS = {
			{"Simple", "", "{where}"},
			{"Stats", "Purse: {purse}", "Holding {held}"},
			{"Rift", "In {area} for {time}", "Rift closes in {rift}"},
			{"Name", "{name}", "{where}"}};

	private EditBox line1, line2, hover, label1, url1, label2, url2, title;
	/** The line the live value buttons type into. */
	private EditBox last;

	public DiscordScreen(Screen parent) {
		super(Component.literal("Discord activity"), parent);
	}

	private EditBox box(int x, int y, int w, int most, String value, String hint, Consumer<String> set) {
		EditBox b = glassField(x, y, w, 14, Component.literal(hint));
		b.setMaxLength(most);
		b.setValue(value);
		b.setHint(Component.literal(hint));
		b.setResponder(set);
		return addRenderableWidget(b);
	}

	@Override
	protected void init() {
		Config c = Config.get();
		int x = left() + 10, y = top();
		line1 = box(x, y + 38, 180, 100, c.rpcLine1, "First line", s -> Config.get().rpcLine1 = s);
		line2 = box(x, y + 66, 180, 100, c.rpcLine2, "Second line", s -> Config.get().rpcLine2 = s);
		hover = box(x, y + 94, 180, 100, c.rpcLargeText, "Shown when the picture is hovered", s -> Config.get().rpcLargeText = s);
		label1 = box(x, y + 190, 80, 32, c.rpcButton1, "Button", s -> Config.get().rpcButton1 = s);
		url1 = box(x + 84, y + 190, 96, 256, c.rpcUrl1, "https://", s -> Config.get().rpcUrl1 = s.trim());
		label2 = box(x, y + 208, 80, 32, c.rpcButton2, "Button", s -> Config.get().rpcButton2 = s);
		url2 = box(x + 84, y + 208, 96, 256, c.rpcUrl2, "https://", s -> Config.get().rpcUrl2 = s.trim());
		box(left() + 200, y + 204, 180, 256, c.rpcLargeImage.startsWith("https://") ? c.rpcLargeImage : "", "Own picture: https://", s -> {
			Config now = Config.get();
			if (s.trim().startsWith("https://")) now.rpcLargeImage = s.trim();
			else if (now.rpcLargeImage.startsWith("https://")) now.rpcLargeImage = "game";
		});
		title = box(left() + 260, y + 128, 112, 100, c.rpcTitle, "Minecraft", s -> Config.get().rpcTitle = s);
		last = line2;
	}

	private static String nextImage(String now, boolean large) {
		if (large) return now.equals("game") ? "head" : "game";
		return now.equals("none") ? "head" : "none";
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		panel(g);
		int x = left() + 10, y = top(), rx = left() + 200;
		Config c = Config.get();
		if (line1.isFocused()) last = line1;
		if (line2.isFocused()) last = line2;
		if (hover.isFocused()) last = hover;
		Draw.text(g, font, "First line", x, y + 28, Theme.MUTED);
		Draw.text(g, font, "Second line", x, y + 56, Theme.MUTED);
		Draw.text(g, font, "Picture text", x, y + 84, Theme.MUTED);
		Draw.text(g, font, "Add a live value", x, y + 112, Theme.MUTED);
		String[][] tokens = {{"{where}", "Where"}, {"{name}", "Name"}};
		for (int i = 0; i < Status.TOKENS.length + tokens.length; i++) {
			String[] t = i < tokens.length ? tokens[i] : Status.TOKENS[i - tokens.length];
			button(g, x + (i % 4) * 46, y + 121 + (i / 4) * 17, 43, t[1], false, mouseX, mouseY, () -> {
				setFocused(last);
				last.insertText(t[0]);
			});
		}
		label2.visible = url2.visible = !c.rpcInvite;
		Draw.text(g, font, c.rpcInvite ? "Your own button (others see it)" : "Link buttons (others see them)", x, y + 180 - 2, Theme.MUTED);

		Draw.text(g, font, "Presets", rx, y + 28, Theme.MUTED);
		for (int i = 0; i < PRESETS.length; i++) {
			String[] p = PRESETS[i];
			boolean on = c.rpcLine1.equals(p[1]) && c.rpcLine2.equals(p[2]);
			button(g, rx + i * 45, y + 38, 43, p[0], on, mouseX, mouseY, () -> {
				line1.setValue(p[1]);
				line2.setValue(p[2]);
			});
		}
		button(g, rx, y + 60, 88, "Big: " + (c.rpcLargeImage.equals("head") ? "your head" : c.rpcLargeImage.equals("game") ? "game icon" : "custom"),
				false, mouseX, mouseY, () -> c.rpcLargeImage = nextImage(c.rpcLargeImage, true));
		button(g, rx + 92, y + 60, 88, "Small: " + (c.rpcSmallImage.equals("head") ? "your head" : c.rpcSmallImage.equals("none") ? "none" : "custom"),
				false, mouseX, mouseY, () -> c.rpcSmallImage = nextImage(c.rpcSmallImage, false));
		button(g, rx, y + 78, 88, "Timer: " + (c.rpcTimer ? "on" : "off"), c.rpcTimer, mouseX, mouseY, () -> c.rpcTimer = !c.rpcTimer);
		button(g, rx + 92, y + 78, 88, "Activity: " + (c.discordPresence ? "on" : "off"), c.discordPresence, mouseX, mouseY, () -> c.discordPresence = !c.discordPresence);

		button(g, rx, y + 96, 88, "Zenith tag: " + (c.rpcZenith ? "on" : "off"), c.rpcZenith, mouseX, mouseY, () -> c.rpcZenith = !c.rpcZenith);
		button(g, rx + 92, y + 96, 88, "Invite: " + (c.rpcInvite ? "on" : "off"), c.rpcInvite, mouseX, mouseY, () -> c.rpcInvite = !c.rpcInvite);

		// How the card reads. Its title is typed right into it.
		int cy = y + 114;
		Draw.round(g, rx, cy, 180, 88, 8, 0xFF2B2D31);
		Draw.text(g, font, "Playing", rx + 8, cy + 4, 0xFFB5BAC1);
		boolean head = c.rpcLargeImage.equals("head"), zenith = c.rpcZenith && c.rpcLargeImage.equals("game");
		Draw.round(g, rx + 8, cy + 16, 44, 44, 6, head ? 0xFF6B4F3A : zenith ? 0xFF5B4B8A : 0xFF4C7A3A);
		Draw.textCentered(g, font, head ? "Head" : zenith ? "Zenith" : "Game", rx + 30, cy + 34, 0xFFFFFFFF);
		if (!c.rpcSmallImage.equals("none") || c.rpcZenith && !zenith) Draw.circle(g, rx + 50, cy + 58, 7, c.rpcSmallImage.equals("none") ? 0xFF5B4B8A : 0xFF6B4F3A);
		int tx = rx + 60, ty = cy + 31;
		for (String line : DiscordPresence.lines()) {
			if (line.isEmpty()) continue;
			Draw.text(g, font, Draw.fit(font, line, 114), tx, ty, 0xFFDBDEE1);
			ty += 10;
		}
		if (c.rpcTimer) Draw.text(g, font, "00:12:34", tx, ty, 0xFF23A55A);
		int bx = rx + 8;
		for (String[] b : new String[][]{c.rpcInvite ? new String[]{"Zenith Discord", DiscordPresence.INVITE} : new String[]{c.rpcButton2, c.rpcUrl2}, {c.rpcButton1, c.rpcUrl1}}) {
			if (b[0].isBlank() || !b[1].startsWith("https://")) continue;
			Draw.round(g, bx, cy + 68, 80, 15, 3, 0xFF4E5058);
			Draw.textCentered(g, font, Draw.fit(font, b[0], 76), bx + 40, cy + 72, 0xFFFFFFFF);
			bx += 84;
		}
		button(g, rx + 92, y + H - 17, 88, "Done", false, mouseX, mouseY, this::onClose);
		Draw.textRight(g, font, "Slurs aren't allowed and can get you blacklisted", rx + 180, y + 10, 0xFFFF99AB);
		super.extractRenderState(g, mouseX, mouseY, partialTick);
	}
}
