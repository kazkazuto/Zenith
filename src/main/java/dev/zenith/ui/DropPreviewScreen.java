package dev.zenith.ui;

import dev.zenith.feature.DropAlerts;
import dev.zenith.feature.scene.DropScenes;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The menu steps aside so a drop preview plays over the game as it really would. Right-click shows the next one
 * (the next rarity's pop-up, or the next scene), left-click plays the same one again, Esc goes back to the menu.
 */
public final class DropPreviewScreen extends Screen {
	public enum Kind { POPUP, SCENE }

	private static final String[][] SCENES = {
			{"Necron's Handle", "CRAZY RARE"}, {"Phoenix", "PET"}, {"Golden Egg", "RNGESUS"}, {"Void Core", "RNGESUS"}};

	private final Screen parent;
	private final Kind kind;
	private int index = -1;
	private String label = "";

	public DropPreviewScreen(Screen parent, Kind kind) {
		super(Component.literal("Drop preview"));
		this.parent = parent;
		this.kind = kind;
	}

	@Override
	protected void init() {
		if (index < 0) next();
	}

	private void next() {
		if (kind == Kind.POPUP) {
			label = DropAlerts.previewNext();
		} else {
			index = (index + 1) % SCENES.length;
			play();
		}
		if (kind == Kind.POPUP) index = Math.max(index, 0);
	}

	private void play() {
		if (kind == Kind.POPUP) {
			label = DropAlerts.previewAgain();
			return;
		}
		String[] s = SCENES[index];
		ItemStack stack = new ItemStack(switch (index) {
			case 0 -> Items.BONE;
			case 1 -> Items.BLAZE_POWDER;
			case 2 -> Items.EGG;
			default -> Items.ENDER_EYE;
		});
		DropScenes.preview(s[1], s[0], () -> stack);
		label = s[0];
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		// No blur or dimming: the preview should look exactly as it does in game.
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		String hint = "Previewing: " + label + "   ·   Right-click: next " + (kind == Kind.POPUP ? "rarity" : "scene") + "   ·   Left-click: again   ·   Esc: back to menu";
		int w = font.width(hint) + 16, x = (width - w) / 2, y = height - 22;
		Draw.round(g, x, y, w, 16, 5, 0xB0101014);
		Draw.textCentered(g, font, hint, width / 2, y + 4, 0xFFE6E6EE);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == 1) next();
		else if (event.button() == 0) play();
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == 256) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		DropScenes.stop();
		DropAlerts.stopPreview();
		minecraft.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
