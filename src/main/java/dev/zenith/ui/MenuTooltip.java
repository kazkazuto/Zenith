package dev.zenith.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/** Short hints and structured menu help. Item stacks keep their own tooltip renderer. */
public record MenuTooltip(String title, String body, String action, Value... values) {
	public record Value(String label, String text, int color) {}

	public static MenuTooltip plain(String text) {
		return new MenuTooltip("", text, "");
	}

	public static void panel(GuiGraphicsExtractor g, Font font, String text, int mx, int my, int width, int height) {
		plain(text).beside(g, font, mx, my, width, height, -1, my, my);
	}

	public void beside(GuiGraphicsExtractor g, Font font, int mx, int my, int width, int height, int panelRight, int rowTop, int rowBottom) {
		draw(g, font, mx, my, width, height, FriendsScreen.base(false), FriendsScreen.base(true),
				FriendsScreen.accent(mx, my), panelRight, rowTop, rowBottom);
	}

	private static List<FormattedCharSequence> lines(Font font, String text, int limit, boolean bold) {
		if (text.isBlank()) return List.of();
		var label = Component.literal(text);
		if (bold) label.withStyle(net.minecraft.ChatFormatting.BOLD);
		return font.split(label, limit);
	}

	void draw(GuiGraphicsExtractor g, Font font, int mx, int my, int width, int height,
			  int start, int end, int accent, int panelRight, int rowTop, int rowBottom) {
		int limit = Math.clamp(width - 28, 1, 222);
		var heading = lines(font, title, limit, true);
		var detail = lines(font, body, limit, false);
		var footer = lines(font, action, limit, false);
		int count = heading.size() + detail.size() + footer.size() + values.length;
		if (count == 0) return;
		int content = 0;
		for (var group : List.of(heading, detail, footer))
			for (var line : group) content = Math.max(content, font.width(line));

		for (Value value : values)
			content = Math.max(content, Math.min(limit, font.width(value.label) + 22 + font.width(value.text)));
		int w = content + 18;
		int gap = !heading.isEmpty() && (!detail.isEmpty() || values.length > 0) ? 4 : 0;
		int rule = footer.isEmpty() ? 0 : 9;
		int step = Math.clamp((height - 19 - gap - rule) / count, 10, 12);
		int visible = Math.max(1, (height - 19 - gap - rule) / step);
		int h = 11 + Math.min(count, visible) * step + gap + rule;
		// Keep the hovered row clear. Prefer the outside of a side panel on wide screens.
		int x = mx + 11, y = Math.max(my + 11, rowBottom + 3);
		if (panelRight >= 0 && panelRight + 8 + w <= width - 4) {
			x = panelRight + 8;
			y = my - 11;
		} else {
			if (x + w > width - 4) x = mx - w - 11;
			if (y + h > height - 4) y = Math.min(my - 11, rowTop - 3) - h;
		}
		x = Math.clamp(x, 4, Math.max(4, width - w - 4));
		y = Math.clamp(y, 4, Math.max(4, height - h - 4));

		// Give even pure black themes a lifted surface. Keep contrast independent of panel opacity.
		int top = Anim.lerpColor(start | 0xFF000000, 0xFF34394D, .38f);
		top = Anim.lerpColor(top, accent, .09f);
		int bottom = Anim.lerpColor(end | 0xFF000000, 0xFF272E40, .42f);
		int highlight = Anim.lerpColor(accent, 0xFFFFFFFF, .60f);
		g.nextStratum();
		Draw.round(g, x - 2, y, w + 4, h + 3, 8, 0x33060915);
		FriendsScreen.gradient(g, x, y, w, h, 6, Anim.withAlpha(top, .99f), Anim.withAlpha(bottom, .99f));
		Draw.roundOutline(g, x, y, w, h, 6, Anim.withAlpha(highlight, .37f));
		int tx = x + 9, ty = y + 8;
		for (var line : heading) {
			g.text(font, line, tx, ty, 0xFFFAFAFF, false);
			ty += step;
		}
		ty += gap;
		for (Value value : values) {
			int room = content - font.width(value.text) - 8;
			Draw.text(g, font, Draw.fit(font, value.label, room), tx, ty, 0xFFC8CCDF);
			Draw.textRight(g, font, value.text, tx + content, ty, value.color);
			ty += step;
		}
		int space = Math.max(0, visible - heading.size() - footer.size() - values.length);
		for (int i = 0; i < Math.min(space, detail.size()); i++) {
			if (i == space - 1 && detail.size() > space) Draw.text(g, font, "…", tx, ty, 0xFFD6DCEB);
			else g.text(font, detail.get(i), tx, ty, heading.isEmpty() ? 0xFFF5F6FF : 0xFFD6DCEB, false);
			ty += step;
		}
		if (!footer.isEmpty()) {
			Draw.rect(g, tx, ty + 2, content, 1, 0x2FFFFFFF);
			ty += rule;
			for (var line : footer) {
				g.text(font, line, tx, ty, highlight, false);
				ty += step;
			}
		}
	}
}
