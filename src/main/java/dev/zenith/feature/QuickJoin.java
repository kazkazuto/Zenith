package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.ui.Anim;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Theme;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

/**
 * A "DragSim" button on Minecraft's title screen, to the left of the main buttons, that joins dragsim.co in one
 * click, with whether it's up and how many are on. Drawn and clicked through Fabric's screen events, so it never moves the game's own buttons.
 */
public final class QuickJoin {
	public static final String ADDRESS = "dragsim.co";
	private static final Identifier ICON = Identifier.fromNamespaceAndPath(Zenith.ID, "textures/gui/logo.png");
	private static final int W = 122, H = 44;

	private QuickJoin() {
	}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof TitleScreen)) return;
			ServerStatus.refresh();
			ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> draw(s, g, mx, my));
			ScreenMouseEvents.allowMouseClick(screen).register((s, click) -> {
				if (!Config.get().quickJoinButton) return true;
				int[] b = box(s);
				if (!Draw.inside(click.x(), click.y(), b[0], b[1], W, H)) return true;
				connect(s);
				return false;
			});
		});
	}

	/** Where the button sits: left of the column of main buttons, level with the top two. */
	private static int[] box(Screen s) {
		int x = s.width / 2 - 100 - 8 - W;
		int y = s.height / 4 + 48;
		return new int[]{Math.max(4, x), y};
	}

	private static void draw(Screen s, GuiGraphicsExtractor g, int mx, int my) {
		if (!Config.get().quickJoinButton) return;
		Font font = Minecraft.getInstance().font;
		int[] b = box(s);
		int x = b[0], y = b[1];
		boolean hover = Draw.inside(mx, my, x, y, W, H);
		Draw.round(g, x, y, W, H, 6, hover ? 0xE61C2030 : 0xD9101219);
		Draw.roundOutline(g, x, y, W, H, 6, hover ? Theme.accent(x, y) : Anim.withAlpha(Theme.accent(x, y), 0.55f));
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x + 7, y + 10);
		pose.scale(24f / 256f, 24f / 256f);
		g.blit(RenderPipelines.GUI_TEXTURED, ICON, 0, 0, 0f, 0f, 256, 256, 256, 256);
		pose.popMatrix();
		Draw.text(g, font, "DragSim", x + 37, y + 7, 0xFFFFFFFF);
		Draw.text(g, font, "Quick join", x + 37, y + 18, hover ? Theme.TEXT : Theme.MUTED);
		Draw.text(g, font, Draw.fit(font, ServerStatus.line(), W - 40), x + 37, y + 30, Theme.MUTED);
	}

	/**
	 * Joins dragsim.co as the Multiplayer screen would. Done by reflection on ConnectScreen.startConnecting, filling
	 * each parameter by its type, so a small change to that method's parameters between versions doesn't break it.
	 */
	public static void connect(Screen parent) {
		Minecraft mc = Minecraft.getInstance();
		try {
			Class<?> addressClass = Class.forName("net.minecraft.client.multiplayer.resolver.ServerAddress");
			Object address = addressClass.getMethod("parseString", String.class).invoke(null, ADDRESS);
			Class<?> dataClass = Class.forName("net.minecraft.client.multiplayer.ServerData");
			Object data = null;
			for (Constructor<?> c : dataClass.getConstructors()) {
				Class<?>[] p = c.getParameterTypes();
				if (p.length < 2 || p[0] != String.class || p[1] != String.class) continue;
				Object[] args = new Object[p.length];
				args[0] = "DragSim";
				args[1] = ADDRESS;
				for (int i = 2; i < p.length; i++) args[i] = fill(p[i]);
				data = c.newInstance(args);
				break;
			}
			acceptServerPack(dataClass, data);
			Class<?> connect = Class.forName("net.minecraft.client.gui.screens.ConnectScreen");
			for (Method m : connect.getMethods()) {
				if (!m.getName().equals("startConnecting")) continue;
				Class<?>[] p = m.getParameterTypes();
				Object[] args = new Object[p.length];
				for (int i = 0; i < p.length; i++) {
					if (Screen.class.isAssignableFrom(p[i])) args[i] = parent;
					else if (p[i] == Minecraft.class) args[i] = mc;
					else if (p[i] == addressClass) args[i] = address;
					else if (p[i] == dataClass) args[i] = data;
					else args[i] = fill(p[i]);
				}
				m.invoke(null, args);
				return;
			}
			Zenith.LOG.warn("Quick join: no ConnectScreen.startConnecting found");
		} catch (ReflectiveOperationException | RuntimeException e) {
			Zenith.LOG.warn("Quick join to {} failed", ADDRESS, e);
		}
	}

	/** DragSim uses a server resource pack: mark it as accepted for this join so there's no prompt. */
	private static void acceptServerPack(Class<?> dataClass, Object data) {
		if (data == null) return;
		try {
			for (Method m : dataClass.getMethods()) {
				if (!m.getName().equals("setResourcePackStatus") || m.getParameterCount() != 1 || !m.getParameterTypes()[0].isEnum()) continue;
				for (Object constant : m.getParameterTypes()[0].getEnumConstants()) {
					if (constant.toString().equals("ENABLED")) {
						m.invoke(data, constant);
						return;
					}
				}
			}
		} catch (ReflectiveOperationException | RuntimeException e) {
			Zenith.LOG.debug("Couldn't pre-accept the server resource pack", e);
		}
	}

	/** A sensible value for a parameter we don't care about: false, OTHER for an enum (server type), else null. */
	@SuppressWarnings({"unchecked", "rawtypes"})
	private static Object fill(Class<?> type) {
		if (type == boolean.class) return false;
		if (type == int.class) return 0;
		if (type.isEnum()) {
			for (Object e : type.getEnumConstants()) if (((Enum) e).name().equals("OTHER")) return e;
			return type.getEnumConstants()[0];
		}
		return null;
	}
}
