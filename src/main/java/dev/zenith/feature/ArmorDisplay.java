package dev.zenith.feature;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.feature.custom.ItemCustomizer;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ChoiceSetting;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Hud;
import dev.zenith.ui.HudStyle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/** The armor you're wearing, drawn the way your slots draw it, so dyes, skins and your own looks all show. */
public final class ArmorDisplay extends Feature implements Hud.Element {
	public enum Direction {ACROSS, DOWN}

	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final int PAD = 3, CELL = 18, NAME = 160;

	private final ChoiceSetting<Direction> direction = add(new ChoiceSetting<>("direction", "Direction", "Pieces side by side, or one under the other.", Direction.ACROSS));
	private final BoolSetting names = add(new BoolSetting("names", "Names", "Each piece's name beside it. Needs the direction set to Down.", false));

	public ArmorDisplay() {
		super("armorDisplay", "Armor Display", "The armor you're wearing on screen, with its dyes, skins and custom looks. From Eclipse by StylerWKeys.", Category.DISPLAY, false);
	}

	@Override
	public void init() {
		Hud.register(this);
	}

	private List<ItemStack> pieces(boolean sample) {
		List<ItemStack> out = new ArrayList<>();
		var player = Minecraft.getInstance().player;
		if (player != null && (sample || enabled())) for (EquipmentSlot slot : SLOTS) {
			ItemStack piece = player.getItemBySlot(slot);
			if (!piece.isEmpty()) out.add(piece);
		}
		if (out.isEmpty() && sample) for (var item : List.of(Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS)) out.add(new ItemStack(item));
		return out;
	}

	private boolean down() {
		return direction.get() == Direction.DOWN;
	}

	private static Component name(ItemStack piece) {
		Component own = ItemCustomizer.renamed(piece);
		return own != null ? own : piece.getHoverName();
	}

	@Override
	public int[] size(boolean sample) {
		List<ItemStack> pieces = pieces(sample);
		if (pieces.isEmpty()) return null;
		int along = pieces.size() * CELL - 2 + PAD * 2, across = 16 + PAD * 2;
		if (!down()) return new int[]{along, across};
		if (names.on()) {
			Font font = Minecraft.getInstance().font;
			int widest = 0;
			for (ItemStack piece : pieces) widest = Math.max(widest, Math.min(NAME, font.width(name(piece))));
			across += widest + 6;
		}
		return new int[]{across, along};
	}

	@Override
	public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
		int[] size = size(sample);
		if (size == null) return;
		Font font = Minecraft.getInstance().font;
		HudStyle.panel(g, x, y, size[0], size[1]);
		int px = x + PAD, py = y + PAD;
		for (ItemStack piece : pieces(sample)) {
			g.item(piece, px, py);
			g.itemDecorations(font, piece, px, py);
			if (!down()) {
				px += CELL;
				continue;
			}
			if (names.on()) {
				var line = font.split(name(piece), NAME);
				if (!line.isEmpty()) g.text(font, line.getFirst(), px + 20, py + 4, 0xFFFFFFFF, true);
			}
			py += CELL;
		}
	}

	@Override
	public String id() {
		return id;
	}

	@Override
	public String name() {
		return name;
	}

	@Override
	public float defaultX() {
		return .75f;
	}

	@Override
	public float defaultY() {
		return .93f;
	}
}
