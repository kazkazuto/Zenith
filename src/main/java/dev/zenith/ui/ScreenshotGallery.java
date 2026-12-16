package dev.zenith.ui;

import com.mojang.blaze3d.platform.NativeImage;
import dev.zenith.Zenith;
import dev.zenith.feature.Screenshots;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Your screenshots: a grid of them, newest first, and each one large with copy, open and delete. */
public final class ScreenshotGallery extends Screen {
	private static final int CELL_W = 128, CELL_H = 72, GAP = 10, TOP = 36;

	private record Hit(int x, int y, int w, int h, Runnable press) {
	}

	/** A loaded picture; width 0 while it loads or when it couldn't be read. */
	private static final class Picture {
		Identifier id;
		int width, height;
	}

	private final Screen back;
	/** Set when opened from a chat: each picture can be sent there. */
	private final java.util.function.Consumer<File> pick;
	private final List<Hit> hits = new ArrayList<>();
	private final Map<String, Picture> pictures = new HashMap<>();
	private final ExecutorService loader = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Zenith gallery");
		t.setDaemon(true);
		return t;
	});
	private List<File> files = new ArrayList<>();
	/** The one shown large, or -1 for the grid. */
	private int open = -1;
	private float scroll;
	private int rows;
	private boolean sure, closed;
	/** A picture to open on, the first time round. */
	private File start;

	public ScreenshotGallery(Screen back) {
		this(back, null);
	}

	public ScreenshotGallery(Screen back, java.util.function.Consumer<File> pick) {
		super(Component.literal("Screenshots"));
		this.back = back;
		this.pick = pick;
	}

	/** The gallery with {@code file} already open. */
	static ScreenshotGallery at(Screen back, File file) {
		ScreenshotGallery gallery = new ScreenshotGallery(back);
		gallery.start = file;
		return gallery;
	}

	@Override
	protected void init() {
		closed = false;
		files = Screenshots.all();
		if (start != null) {
			open = files.indexOf(start);
			start = null;
		}
		if (open >= files.size()) open = -1;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		hits.clear();
		Draw.rect(g, 0, 0, width, height, 0xC80C0E14);
		if (open >= 0 && open < files.size()) large(g, mouseX, mouseY);
		else grid(g, mouseX, mouseY);
	}

	private void grid(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int cols = Math.max(1, (width - 40 + GAP) / (CELL_W + GAP));
		int left = (width - (cols * (CELL_W + GAP) - GAP)) / 2;
		rows = (files.size() + cols - 1) / cols;
		scroll = Math.clamp(scroll, 0, Math.max(0, rows * (CELL_H + GAP) - (height - TOP - 10)));
		g.enableScissor(0, TOP, width, height);
		for (int i = 0; i < files.size(); i++) {
			int x = left + i % cols * (CELL_W + GAP), y = TOP + 4 + i / cols * (CELL_H + GAP) - Math.round(scroll);
			if (y + CELL_H < TOP || y > height) continue;
			boolean over = mouseY >= TOP && Draw.inside(mouseX, mouseY, x, y, CELL_W, CELL_H);
			Draw.round(g, x - 2, y - 2, CELL_W + 4, CELL_H + 4, 5, over ? Theme.accent(x, y) : 0xFF1C1F29);
			picture(g, files.get(i), 320, x, y, CELL_W, CELL_H);
			int index = i;
			hits.add(new Hit(x, Math.max(y, TOP), CELL_W, y + CELL_H - Math.max(y, TOP), () -> {
				open = index;
				sure = false;
			}));
		}
		g.disableScissor();
		if (files.isEmpty()) Draw.textCentered(g, font, "No screenshots yet. F2 takes one.", width / 2, height / 2, Theme.MUTED);
		Draw.textScaled(g, font, "Screenshots", 20, 12, 1.5f, Theme.TEXT);
		Draw.text(g, font, files.size() + (files.size() == 1 ? " picture" : " pictures"), 30 + Math.round(font.width("Screenshots") * 1.5f), 15, Theme.FAINT);
		int x = button(g, mouseX, mouseY, width - 20, 10, "Close", this::onClose);
		button(g, mouseX, mouseY, x - 6, 10, "Open folder", () -> Util.getPlatform().openFile(Screenshots.folder()));
	}

	private void large(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		File file = files.get(open);
		picture(g, file, 1920, 30, TOP, width - 60, height - TOP - 36);
		Draw.textCentered(g, font, file.getName() + "  ·  " + new SimpleDateFormat("d MMM yyyy, ", Locale.ENGLISH).format(file.lastModified())
				+ Clock.time(java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(file.lastModified()), java.time.ZoneId.systemDefault()))
				+ "  ·  " + (open + 1) + "/" + files.size(), width / 2, 14, Theme.MUTED);
		int y = height - 26;
		int x = button(g, mouseX, mouseY, width / 2 + 122, y, sure ? "Sure?" : "Delete", () -> delete(file));
		x = button(g, mouseX, mouseY, x - 6, y, "Open", () -> Util.getPlatform().openFile(file));
		x = button(g, mouseX, mouseY, x - 6, y, "Copy", () -> Screenshots.copy(file));
		x = button(g, mouseX, mouseY, x - 6, y, "Back", () -> open = -1);
		if (pick != null) button(g, mouseX, mouseY, x - 6, y, "Send to chat", () -> {
			pick.accept(file);
			onClose();
		});
		if (open > 0) button(g, mouseX, mouseY, 26, height / 2, "‹", () -> step(-1));
		if (open < files.size() - 1) button(g, mouseX, mouseY, width - 6, height / 2, "›", () -> step(1));
	}

	/** A button ending at {@code right}; returns where it starts. */
	private int button(GuiGraphicsExtractor g, int mouseX, int mouseY, int right, int y, String label, Runnable press) {
		int w = Math.max(20, font.width(label) + 16), x = right - w;
		boolean over = Draw.inside(mouseX, mouseY, x, y, w, 18);
		Draw.round(g, x, y, w, 18, 6, over ? 0xFF343949 : 0xFF232733);
		Draw.textCentered(g, font, label, x + w / 2, y + 5, over ? Theme.accent(x, y) : Theme.TEXT);
		hits.add(new Hit(x, y, w, 18, press));
		return x;
	}

	private void step(int by) {
		open = Math.clamp(open + by, 0, files.size() - 1);
		sure = false;
	}

	private void delete(File file) {
		if (!sure) {
			sure = true;
			return;
		}
		sure = false;
		try {
			Files.deleteIfExists(file.toPath());
		} catch (Exception e) {
			Toasts.show("Couldn't delete it", false);
			return;
		}
		files.remove(file);
		if (files.isEmpty()) open = -1;
		else open = Math.min(open, files.size() - 1);
	}

	/** The picture fitted into a box, loaded in the background no wider than {@code most}. */
	private void picture(GuiGraphicsExtractor g, File file, int most, int x, int y, int w, int h) {
		Picture p = pictures.computeIfAbsent(most + ":" + file.getPath(), key -> load(file, most));
		if (p.width == 0) {
			Draw.textCentered(g, font, "…", x + w / 2, y + h / 2 - 4, Theme.FAINT);
			return;
		}
		float fit = Math.min(w / (float) p.width, h / (float) p.height);
		int dw = Math.max(1, Math.round(p.width * fit)), dh = Math.max(1, Math.round(p.height * fit));
		g.blit(RenderPipelines.GUI_TEXTURED, p.id, x + (w - dw) / 2, y + (h - dh) / 2, 0f, 0f, dw, dh, dw, dh);
	}

	private Picture load(File file, int most) {
		Picture p = new Picture();
		p.id = Identifier.fromNamespaceAndPath("zenith", "shot/" + System.identityHashCode(p));
		loader.execute(() -> {
			if (closed) return;
			try (InputStream in = Files.newInputStream(file.toPath())) {
				NativeImage image = NativeImage.read(in);
				int w = Math.min(most, image.getWidth()), h = Math.max(1, image.getHeight() * w / image.getWidth());
				if (w != image.getWidth()) {
					NativeImage small = new NativeImage(w, h, false);
					image.resizeSubRectTo(0, 0, image.getWidth(), image.getHeight(), small);
					image.close();
					image = small;
				}
				NativeImage ready = image;
				minecraft.execute(() -> {
					if (closed) {
						ready.close();
						return;
					}
					minecraft.getTextureManager().register(p.id, new DynamicTexture(() -> "zenith screenshot", ready));
					p.width = w;
					p.height = h;
				});
			} catch (Exception e) {
				Zenith.LOG.debug("Couldn't read {}", file, e);
			}
		});
		return p;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit h = hits.get(i);
			if (!Draw.inside(event.x(), event.y(), h.x, h.y, h.w, h.h)) continue;
			h.press.run();
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		if (open >= 0) step(dy > 0 ? -1 : 1);
		else scroll -= (float) dy * 40;
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (open >= 0) {
			if (event.key() == GLFW.GLFW_KEY_ESCAPE) open = -1;
			else if (event.key() == GLFW.GLFW_KEY_LEFT) step(-1);
			else if (event.key() == GLFW.GLFW_KEY_RIGHT) step(1);
			else return super.keyPressed(event);
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		minecraft.setScreen(back);
	}

	@Override
	public void removed() {
		closed = true;
		for (Picture p : pictures.values()) if (p.width > 0) minecraft.getTextureManager().release(p.id);
		pictures.clear();
	}
}
