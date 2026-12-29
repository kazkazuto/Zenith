package dev.zenith.feature.item;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.Text;
import dev.zenith.mixin.ContainerScreenAccess;
import dev.zenith.ui.Draw;
import dev.zenith.ui.HudStyle;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.Slot;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Over the Manage Auctions menu: what you've sold, and what you'd make if everything listed sold too. */
public final class AuctionTotal extends Feature {
	private static final Pattern PRICE = Pattern.compile("^Buy it now: ([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*([KkMmBbTt])?\\s*coins?$");

	public AuctionTotal() {
		super("auctionTotal", "Auction Total", "What your auctions make if they all sell.", Category.INVENTORY, true);
	}

	@Override
	public void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> menu) || !Text.plain(screen.getTitle()).trim().startsWith("Manage Auctions")) return;
			ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> {
				if (!enabled()) return;
				long sold = 0, listed = 0;
				for (Slot slot : menu.getMenu().slots) {
					if (mc.player == null || slot.container == mc.player.getInventory()) continue;
					var lore = slot.getItem().get(DataComponents.LORE);
					if (lore == null) continue;
					long coins = -1;
					boolean isSold = false, ended = false;
					for (var c : lore.lines()) {
						String line = Text.plain(c).trim();
						Matcher m = PRICE.matcher(line);
						if (coins < 0 && m.matches()) coins = coins(m.group(1), m.group(2));
						else if (line.startsWith("Status:")) {
							isSold |= line.toLowerCase(Locale.ROOT).contains("sold");
							ended |= !isSold && !line.toLowerCase(Locale.ROOT).contains("active");
						}
					}
					if (coins < 0) continue;
					if (isSold) sold += coins;
					else if (!ended) listed += coins;
				}
				if (sold + listed == 0) return;
				var font = Minecraft.getInstance().font;
				String text = (sold > 0 ? "Sold: §6" + shorten(sold) + "  §r" : "") + "If all sell: §6" + shorten(sold + listed);
				ContainerScreenAccess a = (ContainerScreenAccess) menu;
				int x = a.zenith$leftPos(), y = a.zenith$topPos() - 18, wide = font.width(text) + 14;
				HudStyle.panel(g, x, y, wide, 15);
				Draw.text(g, font, text, x + 7, y + 4, 0xFFFFFFFF);
			});
		});
	}

	private static long coins(String digits, String suffix) {
		double v = Double.parseDouble(digits.replace(",", ""));
		if (suffix != null) v *= switch (Character.toLowerCase(suffix.charAt(0))) {
			case 'k' -> 1e3;
			case 'm' -> 1e6;
			case 't' -> 1e12;
			default -> 1e9;
		};
		return Math.round(v);
	}

	private static String shorten(long v) {
		if (v >= 999_995_000_000_000L) return String.format(Locale.ROOT, "%.2fQ", v / 1e15);
		if (v >= 999_995_000_000L) return String.format(Locale.ROOT, "%.2fT", v / 1e12);
		if (v >= 1_000_000_000) return String.format(Locale.ROOT, "%.2fB", v / 1e9);
		if (v >= 1_000_000) return String.format(Locale.ROOT, "%.1fM", v / 1e6);
		if (v >= 1_000) return String.format(Locale.ROOT, "%.1fk", v / 1e3);
		return String.valueOf(v);
	}
}
