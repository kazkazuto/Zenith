package dev.zenith.feature.mining;

import dev.zenith.Zenith;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Theme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** The wormhole map, full screen: drag to move, scroll to zoom, step through the layers and flag spots. */
final class WormholeMapScreen extends Screen {
	private record Button(int x, int y, int w, int h, Runnable press) {
	}

	private final WormholeExplorer map;
	private final List<Button> buttons = new ArrayList<>();
	private double centerX, centerZ;
	private int layer, zoom = 4;
	private WormholeExplorer.Kind kind = WormholeExplorer.Kind.FLAG;
	private EditBox name;

	WormholeMapScreen(WormholeExplorer map) {
		super(Component.literal("Wormhole map"));
		this.map = map;
		recenter();
	}

	private void recenter() {
		Vec3 at = net.minecraft.client.Minecraft.getInstance().player.position();
		centerX = at.x;
		centerZ = at.z;
		layer = WormholeExplorer.layer(at.y);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	protected void init() {
		String old = name == null ? "" : name.getValue();
		name = new EditBox(font, 10, height - 26, 110, 16, Component.literal("Flag name"));
		name.setMaxLength(24);
		name.setValue(old);
		name.setHint(Component.literal("Flag name"));
		addRenderableWidget(name);
	}

	private int mapLeft() {
		return 130;
	}

	private int screenX(double x) {
		return (int) Math.floor(mapLeft() + (width - mapLeft()) / 2.0 + (x - centerX) * zoom);
	}

	private int screenZ(double z) {
		return (int) Math.floor(height / 2.0 + (z - centerZ) * zoom);
	}

	private void button(GuiGraphicsExtractor g, int x, int y, int w, String text, boolean on, int mouseX, int mouseY, Runnable press) {
		boolean over = Draw.inside(mouseX, mouseY, x, y, w, 16);
		Draw.round(g, x, y, w, 16, 5, over ? Theme.FIELD_HOVER : Theme.FIELD);
		if (on) Draw.roundOutline(g, x, y, w, 16, 5, Theme.accent(x, y));
		Draw.textCentered(g, font, text, x + w / 2, y + 4, on ? Theme.TEXT : Theme.MUTED);
		buttons.add(new Button(x, y, w, 16, press));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		Theme.refresh();
		buttons.clear();
		Draw.rect(g, 0, 0, width, height, 0xE60B0D12);
		// The map itself: whole blocks, lined up with the screen.
		int mapWidth = width - mapLeft();
		int fromX = (int) Math.floor(centerX - mapWidth / 2.0 / zoom) - 1, fromZ = (int) Math.floor(centerZ - height / 2.0 / zoom) - 1;
		g.enableScissor(mapLeft(), 0, width, height);
		map.cells(g, layer, fromX, fromZ, mapWidth / zoom + 3, height / zoom + 3, zoom, screenX(fromX), screenZ(fromZ));
		map.dots(g, layer, this::screenX, this::screenZ, Math.max(2, zoom / 2));
		String hover = null;
		for (WormholeExplorer.Flag f : map.flags) {
			if (WormholeExplorer.layer(f.at().y) != layer) continue;
			int x = screenX(f.at().x), y = screenZ(f.at().z);
			Draw.circle(g, x, y, 4, f.kind().color);
			Draw.textCentered(g, font, f.label(), x, y - 14, 0xFFFFFFFF);
			if (Math.hypot(mouseX - x, mouseY - y) <= 6) hover = "Right click to remove " + f.label();
		}
		if (minecraft.player != null && WormholeExplorer.layer(minecraft.player.getY()) == layer) {
			Vec3 at = minecraft.player.position(), dir = Vec3.directionFromRotation(0, minecraft.player.getYRot());
			int x = screenX(at.x), y = screenZ(at.z);
			Draw.circle(g, x, y, 4, 0xFFFFD84D);
			Draw.rect(g, x + (int) Math.round(dir.x * 8) - 1, y + (int) Math.round(dir.z * 8) - 1, 3, 3, 0xFFFFD84D);
		}
		g.disableScissor();

		Draw.round(g, 4, 4, mapLeft() - 8, height - 8, 8, Theme.PANEL);
		Draw.text(g, font, "Wormhole map", 10, 12, Theme.TEXT);
		int y = 28;
		Draw.text(g, font, "Layer", 10, y, Theme.MUTED);
		y += 12;
		List<Integer> layers = map.layerList();
		if (!layers.contains(layer)) layers.add(layer);
		layers.sort(java.util.Comparator.reverseOrder());
		// The layers around the one shown, highest first.
		int at = layers.indexOf(layer), first = Math.clamp(at - 2, 0, Math.max(0, layers.size() - 5));
		int mine = minecraft.player == null ? Integer.MIN_VALUE : WormholeExplorer.layer(minecraft.player.getY());
		for (int i = first; i < Math.min(layers.size(), first + 5); i++) {
			int l = layers.get(i);
			button(g, 10, y, 110, "Y " + l * WormholeExplorer.LAYER + " to " + (l * WormholeExplorer.LAYER + WormholeExplorer.LAYER - 1) + (l == mine ? " •" : ""), l == layer, mouseX, mouseY, () -> layer = l);
			y += 18;
		}
		button(g, 10, y, 110, "Follow me", false, mouseX, mouseY, this::recenter);
		y += 26;
		Draw.text(g, font, "Flag", 10, y, Theme.MUTED);
		y += 12;
		int i = 0;
		for (WormholeExplorer.Kind k : WormholeExplorer.Kind.values()) {
			int x = 10 + (i % 2) * 56, row = y + (i / 2) * 18;
			button(g, x, row, 54, k.label, k == kind, mouseX, mouseY, () -> kind = k);
			Draw.circle(g, x + 4, row + 8, 2, k.color);
			i++;
		}
		y += 40;
		button(g, 10, y, 110, "Flag where I stand", false, mouseX, mouseY, () -> {
			if (minecraft.player != null) map.flag(kind, name.getValue(), minecraft.player.position());
		});
		Draw.text(g, font, "Right click: flag", 10, height - 64, Theme.MUTED);
		Draw.text(g, font, "Drag: move, scroll: zoom", 10, height - 52, Theme.MUTED);
		Draw.text(g, font, "Up, down: layer", 10, height - 40, Theme.MUTED);
		if (hover != null) Draw.textCentered(g, font, hover, mapLeft() + mapWidth / 2, height - 20, 0xFFFFFFFF);
		super.extractRenderState(g, mouseX, mouseY, partialTick);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == 0) for (Button b : buttons) {
			if (!Draw.inside(event.x(), event.y(), b.x, b.y, b.w, b.h)) continue;
			b.press.run();
			return true;
		}
		if (event.button() == 1 && event.x() >= mapLeft()) {
			for (WormholeExplorer.Flag f : map.flags) {
				if (WormholeExplorer.layer(f.at().y) != layer || Math.hypot(event.x() - screenX(f.at().x), event.y() - screenZ(f.at().z)) > 6) continue;
				map.flags.remove(f);
				return true;
			}
			double x = centerX + (event.x() - mapLeft() - (width - mapLeft()) / 2.0) / zoom;
			double z = centerZ + (event.y() - height / 2.0) / zoom;
			// Your own height if you're on this layer, its middle if not.
			double py = minecraft.player == null ? 0 : minecraft.player.getY();
			map.flag(kind, name.getValue(), new Vec3(x, WormholeExplorer.layer(py) == layer ? py : layer * WormholeExplorer.LAYER + WormholeExplorer.LAYER / 2.0, z));
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (event.button() != 0 || event.x() < mapLeft()) return super.mouseDragged(event, dx, dy);
		centerX -= dx / zoom;
		centerZ -= dy / zoom;
		return true;
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		zoom = Math.clamp(zoom + (int) Math.signum(dy), 1, 12);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (name.isFocused()) return super.keyPressed(event);
		if (Zenith.WORMHOLE_MAP_KEY.matches(event)) {
			onClose();
			return true;
		}
		if (event.key() == GLFW.GLFW_KEY_UP || event.key() == GLFW.GLFW_KEY_PAGE_UP) layer++;
		else if (event.key() == GLFW.GLFW_KEY_DOWN || event.key() == GLFW.GLFW_KEY_PAGE_DOWN) layer--;
		else return super.keyPressed(event);
		return true;
	}
}
