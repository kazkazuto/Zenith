package dev.zenith.feature.auction;

import dev.zenith.Config;
import dev.zenith.feature.price.ItemPrices;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Theme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.SignBlockEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** What the auction search sign becomes: a box to type in, then your recent searches or the item names that match. */
public final class AuctionSearchScreen extends Screen {
	private static final int WIDTH = 220, ROW = 16, MATCHES = 7;

	private final SignBlockEntity sign;
	private final boolean front;
	private EditBox text;
	private boolean answered;
	/** The row the arrow keys are on, or -1 for what's typed. */
	private int picked = -1;
	private String typed = "";

	public AuctionSearchScreen(SignBlockEntity sign, boolean front) {
		super(Component.literal("Auction search"));
		this.sign = sign;
		this.front = front;
	}

	private int left() {
		return (width - WIDTH) / 2;
	}

	private int top() {
		return Math.max(8, height / 2 - 90);
	}

	@Override
	protected void init() {
		text = new EditBox(font, left() + 10, top() + 26, WIDTH - 20, 16, Component.literal("Item name"));
		text.setMaxLength(40);
		text.setHint(Component.literal("Item name, or part of it"));
		text.setValue(typed);
		text.setResponder(s -> {
			typed = s;
			picked = -1;
		});
		addRenderableWidget(text);
		setInitialFocus(text);
	}

	private List<String> rows() {
		String q = typed.trim().toLowerCase(Locale.ROOT);
		if (q.isEmpty()) return Config.get().ahRecent;
		List<String> out = new ArrayList<>();
		for (String s : Config.get().ahRecent) if (s.toLowerCase(Locale.ROOT).contains(q)) out.add(s);
		// Names that start with what's typed before names that only contain it.
		for (boolean start : new boolean[]{true, false})
			for (String name : ItemPrices.itemNames()) {
				if (out.size() >= MATCHES) return out;
				String n = name.toLowerCase(Locale.ROOT);
				if ((start ? n.startsWith(q) : n.contains(q)) && out.stream().noneMatch(name::equalsIgnoreCase)) out.add(name);
			}
		return out;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		List<String> rows = rows();
		int x = left(), y = top();
		int h = 48 + 14 + Math.max(1, rows.size()) * ROW + 20;
		Draw.round(g, x, y, WIDTH, h, 8, Theme.CARD);
		Draw.roundOutline(g, x, y, WIDTH, h, 8, Theme.accentSoft(x, y, 0.5f));
		Draw.text(g, font, "Search the auction house", x + 10, y + 10, Theme.accent(x + 10, y));
		int ry = y + 50;
		Draw.text(g, font, typed.trim().isEmpty() ? "Recent" : "Matches", x + 10, ry, Theme.FAINT);
		ry += 12;
		if (rows.isEmpty()) Draw.text(g, font, typed.trim().isEmpty() ? "Nothing searched yet" : "Press Enter to search for it", x + 10, ry + 4, Theme.MUTED);
		for (int i = 0; i < rows.size(); i++) {
			boolean over = i == picked || Draw.inside(mouseX, mouseY, x + 5, ry, WIDTH - 10, ROW);
			if (over) Draw.round(g, x + 5, ry, WIDTH - 10, ROW, 4, Theme.CARD_HOVER);
			AuctionSearch.icon(g, rows.get(i), x + 10, ry + 2);
			Draw.text(g, font, AuctionSearch.fit(rows.get(i), WIDTH - 40), x + 26, ry + 4, over ? Theme.TEXT : Theme.MUTED);
			ry += ROW;
		}
		Draw.text(g, font, "Enter searches, Esc goes back", x + 10, y + h - 14, Theme.FAINT);
		super.extractRenderState(g, mouseX, mouseY, partialTick);
	}

	private void search(String query) {
		if (answered) return;
		answered = true;
		AuctionSearch.submit(sign, front, query);
		minecraft.setScreen(null);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		List<String> rows = rows();
		if (key == 257 || key == 335) {
			search(picked >= 0 && picked < rows.size() ? rows.get(picked) : typed);
			return true;
		}
		if (key == 264 || key == 265) {
			picked = Math.clamp(picked + (key == 264 ? 1 : -1), -1, rows.size() - 1);
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		List<String> rows = rows();
		for (int i = 0; i < rows.size(); i++) {
			if (Draw.inside((int) event.x(), (int) event.y(), left() + 5, top() + 62 + i * ROW, WIDTH - 10, ROW)) {
				search(rows.get(i));
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public void onClose() {
		// The server is waiting on the sign: hand it back untouched.
		if (!answered) {
			answered = true;
			AuctionSearch.submit(sign, front, null);
		}
		super.onClose();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
