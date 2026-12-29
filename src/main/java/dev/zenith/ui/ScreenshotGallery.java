package dev.zenith.ui;

import com.mojang.blaze3d.platform.NativeImage;
import dev.zenith.Zenith;
import dev.zenith.Config;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Your screenshots: a grid of them, newest first, and each one large with copy, open and delete. */
public final class ScreenshotGallery extends Screen {
	private static final int TOP = 42, INK = 0xFFF3F6FF, MUTED = 0xFFA6AFC6, ACCENT = 0xFFA7C1FF;
	private static final SimpleDateFormat DATE = new SimpleDateFormat("MMM d, yyyy", Locale.ENGLISH);
	private int mx, my;
	private boolean settings;

	private record Hit(int x, int y, int w, int h, Runnable press) {
	}

	/** A loaded picture; width 0 while it loads or when it couldn't be read. */
	private static final class Picture {
		Identifier id;
		int width, height;
		volatile boolean evicted, failed;
	}

	private final Screen back;
	/** Set when opened from a chat: each picture can be sent there. */
	private final java.util.function.Consumer<File> pick;
	private final List<Hit> hits = new ArrayList<>();
	private final LinkedHashMap<File, Picture> thumbs = new LinkedHashMap<>(64, .75f, true);
	private final LinkedHashMap<File, Picture> full = new LinkedHashMap<>(4, .75f, true);
	private final ExecutorService loader = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Zenith gallery");
		t.setDaemon(true);
		return t;
	});
	private List<File> files = new ArrayList<>();
	/** The one shown large, or -1 for the grid. */
	private int open = -1;
	private float scroll;
	private int pitch;

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		// The viewer controls its own backdrop opacity.
	}
	private boolean sure;
	private volatile boolean closed;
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
		File current = open >= 0 && open < files.size() ? files.get(open) : start;
		files = Screenshots.all();
		if (Config.get().galleryOldest) java.util.Collections.reverse(files);
		if (current != null) open = files.indexOf(current);
		start = null;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		hits.clear();
		mx = mouseX;
		my = mouseY;
		Config c = Config.get();
		Theme.refresh();
		if (open >= 0 && open < files.size()) {
			Draw.rect(g, 0, 0, width, height, Anim.withAlpha(0xFF04060D, Math.clamp(c.galleryDim, 25, 100) / 100f));
			large(g);
			return;
		}
		g.fillGradient(0, 0, width, height, 0xEF12182A, 0xF6090C14);
		int pad = width < 440 ? 10 : 20;
		Draw.rect(g, pad, 34, width - pad * 2, 1, 0x20FFFFFF);
		int x = pad;
		if (width >= 436) {
			Draw.textScaled(g, font, "Screenshots", x, 11, 1.35f, INK);
			x += Math.round(font.width("Screenshots") * 1.35f) + 18;
		}
		button(g, x, 8, 72, "Gallery  " + files.size(), !settings, () -> settings = false);
		button(g, x + 76, 8, 60, "Settings", settings, () -> settings = true);
		button(g, width - pad - 106, 8, 84, "Open folder", false, () -> Util.getPlatform().openFile(Screenshots.folder()));
		button(g, width - pad - 18, 8, 18, "×", false, this::onClose);
		if (settings) preferences(g, c);
		else grid(g, c, pad);
	}

	private void grid(GuiGraphicsExtractor g, Config c, int pad) {
		int gap = Math.clamp(c.galleryGap, 4, 16);
		int room = width - pad * 2;
		int cols = c.galleryColumns == 0 ? Math.clamp((room + gap) / 132, 2, 8) : Math.clamp(c.galleryColumns, 1, 8);
		int cw = (room + gap) / cols - gap;
		int ch = Math.min(Math.round(cw * 9 / 16f), height - TOP - 28);
		int left = (width - (cw + gap) * cols + gap) / 2;
		int caption = c.galleryDates && cw >= 66 ? 16 : 0;
		pitch = ch + caption + gap;
		int total = (files.size() + cols - 1) / cols * pitch + 4;
		scroll = Math.clamp(scroll, 0, Math.max(0, total - (height - TOP - 4)));
		g.enableScissor(0, TOP, width, height);
		for (int i = (int) scroll / pitch * cols; i < files.size(); i++) {
			int x = left + i % cols * (cw + gap), y = TOP + 2 + i / cols * pitch - Math.round(scroll);
			if (y > height) break;
			boolean over = my >= TOP && Draw.inside(mx, my, x, y, cw, ch + caption);
			File file = files.get(i);
			Draw.round(g, x - 2, y - 2, cw + 4, ch + 4 + caption, 4, over ? 0xFF303D5D : 0xFF181E2B);
			picture(g, file, 384, x, y, cw, ch);
			if (over) Draw.roundOutline(g, x - 2, y - 2, cw + 4, ch + 4 + caption, 4, ACCENT);
			if (caption > 0) Draw.text(g, font, Draw.fit(font, cw < 124 ? DATE.format(file.lastModified()) : date(file), cw - 8), x + 4, y + ch + 4, over ? INK : MUTED);
			int index = i;
			hits.add(new Hit(x, Math.max(y, TOP), cw, y + ch + caption - Math.max(y, TOP), () -> {
				open = index;
				sure = false;
			}));
		}
		g.disableScissor();
		Scrollbar.draw(g, width - 5, TOP, height - TOP - 4, total, scroll, v -> scroll=v);
		if (files.isEmpty()) {
			Draw.textCentered(g, font, "No screenshots yet", width / 2, height / 2 - 6, INK);
			Draw.textCentered(g, font, "Press F2 in game to take one", width / 2, height / 2 + 9, MUTED);
		}
	}

	private String date(File file) {
		return DATE.format(file.lastModified()) + "   " + Clock.time(java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(file.lastModified()), java.time.ZoneId.systemDefault()));
	}

	private void preferences(GuiGraphicsExtractor g, Config c) {
		int w = Math.min(420, width - 28), x = (width - w) / 2;
		int h = Math.min(30, (height - TOP - 12) / 8), y = TOP + Math.max(3, (height - TOP - h * 8) / 3);
		option(g, x, y, w, h, "Images per row", c.galleryColumns == 0 ? "Auto" : "" + c.galleryColumns,
				d -> c.galleryColumns = Math.floorMod(c.galleryColumns + d, 9));
		option(g, x, y += h, w, h, "Spacing", c.galleryGap + " px", d -> c.galleryGap = Math.clamp(c.galleryGap + d * 2, 4, 16));
		option(g, x, y += h, w, h, "Thumbnails", c.galleryFill ? "Fill" : "Fit", d -> c.galleryFill = !c.galleryFill);
		option(g, x, y += h, w, h, "Date captions", c.galleryDates ? "On" : "Off", d -> c.galleryDates = !c.galleryDates);
		option(g, x, y += h, w, h, "Sort by date", c.galleryOldest ? "Oldest first" : "Newest first", d -> {
			c.galleryOldest = !c.galleryOldest;
			java.util.Collections.reverse(files);
		});
		option(g, x, y += h, w, h, "Viewer darkness", c.galleryDim + "%", d -> c.galleryDim = Math.clamp(c.galleryDim + d * 5, 25, 100));
		option(g, x, y += h, w, h, "Show file details", c.galleryDetails ? "On" : "Off", d -> c.galleryDetails = !c.galleryDetails);
		option(g, x, y + h, w, h, "Scroll to change image", c.galleryWheel ? "On" : "Off", d -> c.galleryWheel = !c.galleryWheel);
	}

	private void option(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, String value, java.util.function.IntConsumer set) {
		Draw.round(g, x, y, w, h - 2, 5, 0x0FFFFFFF);
		int cy = y + h / 2 - 1;
		Draw.text(g, font, label, x + 9, cy - 4, INK);
		if (value.equals("On") || value.equals("Off")) {
			boolean enabled = value.equals("On");
			int tx = x + w - 40;
			Draw.round(g, tx, cy - 6, 25, 12, 6, enabled ? ACCENT : 0xFF454D61);
			Draw.circle(g, tx + (enabled ? 19 : 6), cy, 4, enabled ? 0xFF10172A : INK);
			hits.add(new Hit(x, y, w, h - 2, () -> {
				set.accept(1);
				Config.save();
			}));
			return;
		}
		Draw.textCentered(g, font, value, x + w - 68, cy - 4, ACCENT);
		for (int dir : new int[]{-1, 1}) {
			button(g, x + w - 77 + dir * 50, cy - 9, 18, dir < 0 ? "‹" : "›", false, () -> {
				set.accept(dir);
				scroll = 0;
				Config.save();
			});
		}
	}

	private void large(GuiGraphicsExtractor g) {
		File file = files.get(open);
		int cx = width / 2;
		button(g, 10, 8, 64, "‹ Gallery", false, () -> open = -1);
		if (Config.get().galleryDetails) {
			String detail = file.getName() + (width >= 530 ? "   ·   " + date(file) : "");
			Draw.textCentered(g, font, Draw.fit(font, detail, width - 164), cx, 13, INK);
		}
		Draw.textRight(g, font, (open + 1) + " / " + files.size(), width - 14, 13, INK);
		picture(g, file, 1920, 34, 32, width - 68, height - 72);
		if (open > 0) button(g, 7, height / 2 - 10, 20, "‹", false, () -> step(-1));
		if (open + 1 < files.size()) button(g, width - 27, height / 2 - 10, 20, "›", false, () -> step(1));
		int y = height - 29, w = sure ? 218 : pick == null ? 188 : 270, x = cx - w / 2;
		Draw.round(g, x - 4, y - 4, w + 8, 26, 8, 0xF5101521);
		Draw.roundOutline(g, x - 4, y - 4, w + 8, 26, 8, 0x29FFFFFF);
		if (sure) {
			Draw.text(g, font, "Delete file?", x + 6, y + 5, INK);
			button(g, x + 88, y, 62, "Cancel", false, () -> sure = false);
			button(g, x + 154, y, 64, "Delete", false, () -> delete(file));
			return;
		}
		button(g, x, y, 60, "Copy", pick == null, () -> Screenshots.copy(file));
		button(g, x + 64, y, 60, "Open", false, () -> Util.getPlatform().openFile(file));
		button(g, x + 128, y, 60, "Delete", false, () -> sure = true);
		if (pick != null) button(g, x + 192, y, 78, "Attach", true, () -> {
			pick.accept(file);
			onClose();
		});
	}

	private void button(GuiGraphicsExtractor g, int x, int y, int w, String label, boolean primary, Runnable press) {
		boolean over = Draw.inside(mx, my, x, y, w, 18), danger = label.equals("Delete");
		int bg = primary ? ACCENT : danger ? 0xFF402232 : 0xFF21293A;
		Draw.round(g, x, y, w, 18, 5, over ? Anim.lerpColor(bg, 0xFFFFFFFF, .15f) : bg);
		int ink = primary ? 0xFF081125 : danger ? 0xFFFF9CAF : INK;
		int ix = x + (w - font.width(label) - 13) / 2, iy = y + 5;
		boolean icon = true;
		switch (label) {
			case "Copy" -> {
				Draw.roundOutline(g, ix, iy, 7, 7, 1, ink);
				Draw.round(g, ix + 3, iy + 2, 6, 7, 1, bg);
				Draw.roundOutline(g, ix + 3, iy + 2, 6, 7, 1, ink);
			}
			case "Open" -> {
				Draw.rect(g, ix, iy + 2, 1, 7, ink);
				Draw.rect(g, ix, iy + 8, 7, 1, ink);
				Draw.rect(g, ix + 4, iy, 5, 1, ink);
				Draw.rect(g, ix + 8, iy, 1, 5, ink);
				for (int i = 1; i <= 5; i++) Draw.rect(g, ix + 8 - i, iy + i, 1, 1, ink);
			}
			case "Delete" -> {
				Draw.rect(g, ix + 3, iy, 3, 1, ink);
				Draw.rect(g, ix, iy + 1, 9, 1, ink);
				Draw.roundOutline(g, ix + 1, iy + 3, 7, 6, 1, ink);
				Draw.rect(g, ix + 4, iy + 4, 1, 3, ink);
			}
			default -> icon = false;
		}
		Draw.textCentered(g, font, Draw.fit(font, label, w - 4), x + w / 2 + (icon ? 7 : 0), y + 5, ink);
		hits.add(new Hit(x, y, w, 18, press));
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
		var cache = open < 0 ? thumbs : full;
		Picture p = cache.computeIfAbsent(file, key -> load(file, most));
		// Keep all visible thumbnails at the densest scale, but only four full-size textures.
		int limit = open < 0 ? Math.max(80, 8 * (height / Math.max(1, pitch) + 2)) : 4;
		while (cache.size() > limit) release(cache.pollFirstEntry().getValue());
		if (p.width == 0) {
			Draw.textCentered(g, font, p.failed ? "!" : "…", x + w / 2, y + h / 2 - 4, MUTED);
			return;
		}
		boolean fill = open < 0 && Config.get().galleryFill;
		float fit = fill ? Math.max(w / (float) p.width, h / (float) p.height) : Math.min(w / (float) p.width, h / (float) p.height);
		if (fill) g.enableScissor(x, y, x + w, y + h);
		int dw = Math.max(1, Math.round(p.width * fit)), dh = Math.max(1, Math.round(p.height * fit));
		g.blit(RenderPipelines.GUI_TEXTURED, p.id, x + (w - dw) / 2, y + (h - dh) / 2, 0f, 0f, dw, dh, dw, dh);
		if (fill) g.disableScissor();
	}

	private Picture load(File file, int most) {
		Picture p = new Picture();
		p.id = Identifier.fromNamespaceAndPath("zenith", "shot/" + System.identityHashCode(p));
		loader.execute(() -> {
			if (closed || p.evicted) return;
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
					if (closed || p.evicted) {
						ready.close();
						return;
					}
					minecraft.getTextureManager().register(p.id, new DynamicTexture(() -> "zenith screenshot", ready));
					p.width = w;
					p.height = h;
				});
			} catch (Exception e) {
				p.failed = true;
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
		if (settings || sure) return true;
		if (open >= 0) {
			if (Config.get().galleryWheel && dy != 0) step(dy > 0 ? -1 : 1);
		} else scroll -= (float) dy * Math.max(24, pitch / 2);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (open >= 0) {
			if (sure && event.key() == GLFW.GLFW_KEY_ESCAPE) sure = false;
			else if (event.key() == GLFW.GLFW_KEY_ESCAPE) open = -1;
			else if (event.hasControlDown() && event.key() == GLFW.GLFW_KEY_C) Screenshots.copy(files.get(open));
			else if (event.key() == GLFW.GLFW_KEY_LEFT) step(-1);
			else if (event.key() == GLFW.GLFW_KEY_RIGHT) step(1);
			else return super.keyPressed(event);
			return true;
		}
		if (settings && event.key() == GLFW.GLFW_KEY_ESCAPE) {
			settings = false;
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
		loader.shutdownNow();
		thumbs.values().forEach(this::release);
		full.values().forEach(this::release);
		thumbs.clear();
		full.clear();
		super.removed();
	}

	private void release(Picture p) {
		p.evicted = true;
		if (p.width > 0) minecraft.getTextureManager().release(p.id);
	}
}
