package dev.zenith.feature;

import dev.zenith.ui.Hud;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The name that pops up over the hotbar when you change items, as a piece you can move in Edit HUD. The game still
 * writes it, fade, resource pack font and all; this only moves where. With the health and mana bars up it starts above
 * them rather than across them.
 */
public final class HeldItemName implements Hud.Element {
	/** How far above the screen's bottom the game writes it. */
	private static final int GAME_UP = 59, GAME_UP_NO_HEARTS = 45;

	private static final HeldItemName INSTANCE = new HeldItemName();

	private HeldItemName() {
	}

	public static void init() {
		Hud.register(INSTANCE);
		HudElementRegistry.replaceElement(VanillaHudElements.HELD_ITEM_TOOLTIP, original -> (g, delta) -> {
			var pose = g.pose();
			pose.pushMatrix();
			INSTANCE.shift(g);
			original.extractRenderState(g, delta);
			pose.popMatrix();
		});
	}

	/** Moves what the game is about to draw from its usual spot to this piece's. */
	private void shift(GuiGraphicsExtractor g) {
		var mc = Minecraft.getInstance();
		if (mc.gameMode == null) return;
		int[] to = Hud.box(this, true, g.guiWidth(), g.guiHeight());
		// Where the game would put it, after the top bar has moved it up.
		int from = g.guiHeight() - (mc.gameMode.canHurtPlayer() ? GAME_UP : GAME_UP_NO_HEARTS) - lift();
		float scale = Hud.scale(this);
		pose(g, to[0] + to[2] / 2f, to[1], scale, g.guiWidth() / 2f, from);
	}

	private static void pose(GuiGraphicsExtractor g, float toX, float toY, float scale, float fromX, float fromY) {
		g.pose().translate(toX, toY);
		g.pose().scale(scale, scale);
		g.pose().translate(-fromX, -fromY);
	}

	private static int lift() {
		return TopBar.atBottom() ? TopBar.height() : 0;
	}

	@Override
	public String id() {
		return "heldItem";
	}

	@Override
	public String name() {
		return "Held Item Name";
	}

	@Override
	public boolean centered() {
		return true;
	}

	@Override
	public boolean ridesHotbar() {
		return true;
	}

	@Override
	public boolean keepInEditor() {
		return true;
	}

	@Override
	public float defaultX() {
		return .5f;
	}

	@Override
	public float defaultY() {
		var mc = Minecraft.getInstance();
		int w = mc.getWindow().getGuiScaledWidth(), h = Math.max(1, mc.getWindow().getGuiScaledHeight());
		int y = h - (mc.gameMode != null && mc.gameMode.canHurtPlayer() ? GAME_UP : GAME_UP_NO_HEARTS);
		if (StatBars.showing()) {
			int top = Integer.MAX_VALUE;
			for (String id : new String[]{"healthBar", "manaBar"}) {
				Hud.Element bar = Hud.byId(id);
				int[] box = bar == null ? null : Hud.box(bar, true, w, h);
				// Only bars still down by the hotbar: ones moved up or aside aren't in the way.
				if (box != null && box[1] > h / 2 && box[0] < w / 2 + 40 && box[0] + box[2] > w / 2 - 40) top = Math.min(top, box[1] + lift());
			}
			if (top != Integer.MAX_VALUE) y = Math.min(y, top - 11);
		}
		return y / (float) h;
	}

	@Override
	public int[] size(boolean sample) {
		if (!sample) return null;
		var player = Minecraft.getInstance().player;
		var held = player == null || player.getMainHandItem().isEmpty() ? null : player.getMainHandItem().getHoverName();
		return new int[]{held == null ? Minecraft.getInstance().font.width("Held Item Name") + 2 : Minecraft.getInstance().font.width(held) + 2, 9};
	}

	@Override
	public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
		if (!sample) return;
		var mc = Minecraft.getInstance();
		var player = mc.player;
		if (player != null && !player.getMainHandItem().isEmpty()) g.text(mc.font, player.getMainHandItem().getHoverName(), x + 1, y, 0xFFFFFFFF);
		else g.text(mc.font, "Held Item Name", x + 1, y, 0xFFFFFFFF);
	}
}
