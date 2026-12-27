package dev.zenith.feature.world;

import dev.zenith.ui.FrostedScreen;
import dev.zenith.feature.dungeon.BlockPickerScreen;
import dev.zenith.ui.Draw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** The list of block swaps: what becomes what, and where. */
public final class BlockSwapScreen extends FrostedScreen {
	private static final int ROW = 24, W = 340, TOP = 44;

	private final Screen parent;
	private final BlockSwaps feature;
	private int scroll;

	BlockSwapScreen(Screen parent, BlockSwaps feature) {
		super(Component.literal("Block swaps"));
		this.parent = parent;
		this.feature = feature;
	}

	private int left() {
		return (width - W) / 2;
	}

	private int fit() {
		return Math.max(1, (height - TOP - 40) / ROW);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractBackground(g,mouseX,mouseY,partialTick);
		glassPanel(g,4,4,width-8,height-8);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		int x = left();
		Draw.textCentered(g, font, "§dBlock swaps §7(only you see them)", width / 2, 14, 0xFFFFFFFF);
		Draw.textCentered(g, font, "§7Click a block to change it, or the area to move to the next one.", width / 2, 28, 0xFFFFFFFF);
		var swaps = feature.swaps();
		scroll = Math.max(0, Math.min(scroll, swaps.size() - fit()));
		for (int i = 0; i < fit() && i + scroll < swaps.size(); i++) {
			BlockSwaps.Swap s = swaps.get(i + scroll);
			int y = TOP + i * ROW;
			g.fill(x, y, x + W, y + ROW - 3, 0x30FFFFFF);
			button(g, x + 2, y + 2, 96, name(s.from), s.from, mouseX, mouseY);
			Draw.textCentered(g, font, "§7→", x + 106, y + 7, 0xFFFFFFFF);
			button(g, x + 114, y + 2, 96, name(s.to), s.to, mouseX, mouseY);
			button(g, x + 214, y + 2, 84, "§b" + s.where.label, null, mouseX, mouseY);
			button(g, x + 301, y + 2, 20, s.on ? "§aon" : "§8off", null, mouseX, mouseY);
			button(g, x + 323, y + 2, 15, "§c×", null, mouseX, mouseY);
		}
		int y = TOP + Math.min(fit(), swaps.size()) * ROW + 4;
		button(g, x, y, 90, "+ Add a swap", null, mouseX, mouseY);
		button(g, x + 96, y, 140, "+ From the block I see", null, mouseX, mouseY);
		button(g, x + W - 60, y, 60, "Done", null, mouseX, mouseY);
	}

	private void button(GuiGraphicsExtractor g, int x, int y, int w, String label, String icon, int mx, int my) {
		boolean over = mx >= x && mx < x + w && my >= y && my < y + 17;
		Draw.round(g, x, y, w, 17, 3, over ? 0x60FFFFFF : 0x30FFFFFF);
		Block b = icon == null ? null : BlockSwaps.block(icon);
		if (b != null) {
			g.item(new ItemStack(b.asItem()), x + 1, y);
			Draw.text(g, font, Draw.fit(font, label, w - 21), x + 19, y + 5, 0xFFFFFFFF);
		} else Draw.textCentered(g, font, label, x + w / 2, y + 5, 0xFFFFFFFF);
	}

	private static String name(String id) {
		Block b = BlockSwaps.block(id);
		return b == null ? "?" : b.getName().getString();
	}

	private void pick(java.util.function.Consumer<String> into) {
		minecraft.setScreen(new BlockPickerScreen(this, "§dPick a block", b -> {
			into.accept(BuiltInRegistries.BLOCK.getKey(b).toString());
			changed();
		}));
	}

	private void changed() {
		feature.save();
		feature.apply();
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mx = event.x(), my = event.y();
		int x = left();
		var swaps = feature.swaps();
		int shown = Math.min(fit(), swaps.size());
		int row = (int) Math.floor((my - TOP) / ROW);
		if (row >= 0 && row < shown) {
			BlockSwaps.Swap s = swaps.get(row + scroll);
			double at = mx - x;
			if (at >= 2 && at < 98) pick(id -> s.from = id);
			else if (at >= 114 && at < 210) pick(id -> s.to = id);
			else if (at >= 214 && at < 298) s.where = BlockSwaps.Where.values()[(s.where.ordinal() + 1) % BlockSwaps.Where.values().length];
			else if (at >= 301 && at < 321) s.on = !s.on;
			else if (at >= 323 && at < 338) swaps.remove(s);
			else return super.mouseClicked(event, doubleClick);
			changed();
			return true;
		}
		int y = TOP + shown * ROW + 4;
		if (my >= y && my < y + 17) {
			if (mx >= x && mx < x + 90) {
				swaps.add(new BlockSwaps.Swap());
				scroll = swaps.size();
				changed();
			} else if (mx >= x + 96 && mx < x + 236) {
				Minecraft mc = Minecraft.getInstance();
				if (mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK && mc.level != null) {
					BlockSwaps.Swap s = new BlockSwaps.Swap();
					s.from = BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(hit.getBlockPos()).getBlock()).toString();
					swaps.add(s);
					scroll = swaps.size();
					changed();
				}
			} else if (mx >= x + W - 60 && mx < x + W) onClose();
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		scroll -= (int) Math.signum(dy);
		return true;
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
