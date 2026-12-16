package dev.zenith.feature.chat;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.Text;
import dev.zenith.mixin.ChatComponentAccess;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Toasts;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.TextAlignment;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2f;
import org.joml.Vector2f;

/**
 * Right-click a chat line, with chat open, to copy the whole message. The line under the mouse is found by asking the
 * game where it draws each one, so chat scale, line spacing and other chat mods are all taken into account.
 */
public final class CopyChat extends Feature {
	public CopyChat() {
		super("copyChat", "Copy Chat", "With chat open, right-click a message to copy it.", Category.CHAT, true);
	}

	@Override
	public void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof ChatScreen)) return;
			ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> !(enabled() && event.button() == 1 && copy(s.height, event.x(), event.y())));
		});
	}

	private boolean copy(int height, double mouseX, double mouseY) {
		Minecraft mc = Minecraft.getInstance();
		ChatComponent chat = mc.gui.getChat();
		FormattedCharSequence[] hit = new FormattedCharSequence[1];
		double width = ChatComponent.getWidth(mc.options.chatWidth().get()) + 14;
		chat.captureClickableText(new ActiveTextCollector() {
			private Parameters parameters = new Parameters(new Matrix3x2f());

			@Override
			public Parameters defaultParameters() {
				return parameters;
			}

			@Override
			public void defaultParameters(Parameters p) {
				parameters = p;
			}

			@Override
			public void accept(TextAlignment alignment, int x, int y, Parameters p, FormattedCharSequence text) {
				Vector2f top = p.pose().transformPosition(new Vector2f(x, y - 1));
				Vector2f bottom = p.pose().transformPosition(new Vector2f(x, y + 9));
				if (mouseY >= top.y && mouseY < bottom.y && mouseX >= top.x - 4 && mouseX < top.x + width) hit[0] = text;
			}

			@Override
			public void acceptScrolling(net.minecraft.network.chat.Component message, int a, int b, int c, int d, int e, Parameters p) {
			}
		}, height, mc.gui.getGuiTicks(), ChatComponent.DisplayMode.FOREGROUND);
		if (hit[0] == null) return false;
		for (GuiMessage.Line line : ((ChatComponentAccess) chat).zenith$lines()) {
			if (line.content() != hit[0]) continue;
			String text = Text.plain(line.parent().content());
			if (text.isEmpty()) return false;
			mc.keyboardHandler.setClipboard(text);
			Toasts.show("§7Copied §f" + Draw.fit(mc.font, text, 180), true);
			return true;
		}
		return false;
	}
}
