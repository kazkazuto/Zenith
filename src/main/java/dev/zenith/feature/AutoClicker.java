package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.Config.ClickMode;
import dev.zenith.Keys;
import dev.zenith.Zenith;
import dev.zenith.mixin.MinecraftAccess;
import dev.zenith.ui.Toasts;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import org.lwjgl.glfw.GLFW;

/**
 * Clicks left, right or both for you at up to 10 clicks a second. Each button has its own mode:
 * Hold clicks while you hold that mouse button, Toggle clicks from one press of its key to the next.
 * Clicks are spread evenly over the game's 20 ticks a second, so 10 CPS is one click every other tick.
 */
public final class AutoClicker {
	public static final Side LEFT = new Side(true);
	public static final Side RIGHT = new Side(false);

	private AutoClicker() {
	}

	public static void tick(Minecraft mc) {
		// No clicking into the /afk menu while you're away.
		if (Afk.active()) {
			reset();
			return;
		}
		LEFT.tick(mc);
		RIGHT.tick(mc);
	}

	public static void reset() {
		LEFT.toggledOn = false;
		RIGHT.toggledOn = false;
	}

	public static final class Side {
		final boolean left;
		/** Clicks owed, in twentieths of a click; one goes out each time it reaches a whole click. */
		private int owed;
		private boolean clicking;
		boolean toggledOn;
		/** Whether the toggle key, when it's a mouse button, was down last tick: a mouse toggle goes on the press. */
		private boolean mouseWasDown;

		Side(boolean left) {
			this.left = left;
		}

		public ClickMode mode() {
			return left ? Config.get().leftMode : Config.get().rightMode;
		}

		public int cps() {
			return left ? Config.get().leftCps : Config.get().rightCps;
		}

		public KeyMapping toggleKey() {
			return left ? Zenith.LEFT_KEY : Zenith.RIGHT_KEY;
		}

		/** Whether it's clicking (or would be, given a world to click in) right now. */
		public boolean running() {
			return clicking;
		}

		public boolean toggledOn() {
			return toggledOn && mode() == ClickMode.TOGGLE;
		}

		void tick(Minecraft mc) {
			Config c = Config.get();
			KeyMapping key = toggleKey();
			int presses = 0;
			while (key.consumeClick()) presses++;
			if (Keys.isMouse(key)) {
				// A mouse button can share its button with attack or use, which the game gives the click to, so it's
				// read straight off the mouse: one toggle each time it goes down, and only with no menu open.
				boolean down = mc.screen == null && Keys.held(key);
				presses = down && !mouseWasDown ? 1 : 0;
				mouseWasDown = down;
			}
			for (int i = 0; i < presses; i++) {
				if (!c.clickerEnabled || mode() != ClickMode.TOGGLE) continue;
				toggledOn = !toggledOn;
				Toasts.show((left ? "Left" : "Right") + " clicker " + (toggledOn ? "on" : "off"), toggledOn);
			}
			if (mode() != ClickMode.TOGGLE) toggledOn = false;

			boolean menuOk = mc.screen == null || c.clickInMenus && !(mc.screen instanceof dev.zenith.ui.ZenithScreen);
			boolean live = c.clickerEnabled && !dev.zenith.api.Ext.quiet("clicker") && mc.player != null && mc.getConnection() != null && !dev.zenith.api.Ext.freecam() && menuOk;
			boolean wanted = live && switch (mode()) {
				case OFF -> false;
				case HOLD -> Keys.held(left ? mc.options.keyAttack : mc.options.keyUse);
				case TOGGLE -> toggledOn;
			};

			int rate = Math.clamp(cps(), 1, Config.MAX_CPS);
			if (wanted && !clicking) owed = 20 - rate; // so the first click goes out at once
			clicking = wanted;
			if (!wanted) return;
			owed += rate;
			if (owed < 20) return;
			owed -= 20;
			click(mc);
		}

		private void click(Minecraft mc) {
			Screen screen = mc.screen;
			if (screen != null) {
				double x = mc.mouseHandler.getScaledXPos(mc.getWindow()), y = mc.mouseHandler.getScaledYPos(mc.getWindow());
				MouseButtonEvent e = new MouseButtonEvent(x, y, new MouseButtonInfo(left ? GLFW.GLFW_MOUSE_BUTTON_LEFT : GLFW.GLFW_MOUSE_BUTTON_RIGHT, 0));
				screen.mouseClicked(e, false);
				screen.mouseReleased(e);
				return;
			}
			MinecraftAccess game = (MinecraftAccess) mc;
			if (left) {
				// The miss timer throws clicks away for a moment after a swing at nothing; clear it so every click lands.
				game.zenith$setMissTime(0);
				game.zenith$startAttack();
			} else {
				game.zenith$startUseItem();
			}
		}
	}
}
