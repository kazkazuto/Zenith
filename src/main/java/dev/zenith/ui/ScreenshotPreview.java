package dev.zenith.ui;

import com.mojang.blaze3d.platform.NativeImage;
import dev.zenith.Zenith;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;

/**
 * The screenshot you just took, small in the bottom right corner for a few seconds, saying whether it reached the
 * clipboard. With chat or another screen open, clicking it opens it in the gallery.
 */
public final class ScreenshotPreview {
	private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Zenith.ID, "shot/preview");
	private static final int WIDE = 128, FOOT = 14;
	private static final long SHOW = 6_000;

	private static File file;
	private static long shownAt;
	private static Boolean copied;
	/** The thumbnail's height; 0 until it has loaded. */
	private static int tall;

	private ScreenshotPreview() {
	}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
			if (screen instanceof ScreenshotGallery) return;
			ScreenEvents.afterExtract(screen).register((s, g, mouseX, mouseY, delta) -> {
				g.nextStratum();
				draw(g, true);
			});
			ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
				if (!showing() || !Draw.inside(event.x(), event.y(), x(width), y(height), WIDE + 4, tall + FOOT + 4)) return true;
				File open = file;
				file = null;
				mc.setScreen(ScreenshotGallery.at(s, open));
				return false;
			});
		});
	}

	/** With no screen open: called after the rest of Zenith's HUD, so it lies over all of it. */
	public static void drawHud(GuiGraphicsExtractor g) {
		if (Minecraft.getInstance().screen != null || !showing()) return;
		g.nextStratum();
		draw(g, false);
	}

	public static void show(File shot) {
		file = shot;
		shownAt = System.currentTimeMillis();
		copied = null;
		tall = 0;
		Thread thread = new Thread(() -> load(shot), "Zenith screenshot preview");
		thread.setDaemon(true);
		thread.start();
	}

	/** How the copy to the clipboard went. */
	public static void copied(File shot, boolean ok) {
		if (shot.equals(file)) copied = ok;
	}

	private static void load(File shot) {
		try (InputStream in = Files.newInputStream(shot.toPath())) {
			NativeImage image = NativeImage.read(in);
			int w = Math.min(WIDE * 3, image.getWidth()), h = Math.max(1, image.getHeight() * w / image.getWidth());
			NativeImage small = new NativeImage(w, h, false);
			image.resizeSubRectTo(0, 0, image.getWidth(), image.getHeight(), small);
			image.close();
			Minecraft.getInstance().execute(() -> {
				if (!shot.equals(file)) {
					small.close();
					return;
				}
				Minecraft.getInstance().getTextureManager().register(TEXTURE, new DynamicTexture(() -> "zenith screenshot preview", small));
				tall = Math.max(1, h * WIDE / w);
			});
		} catch (Exception e) {
			Zenith.LOG.debug("Couldn't read {}", shot, e);
		}
	}

	private static boolean showing() {
		return file != null && tall > 0 && System.currentTimeMillis() - shownAt < SHOW;
	}

	private static boolean onLeft() {
		var corner = dev.zenith.feature.Screenshots.corner();
		return corner == dev.zenith.feature.Screenshots.Corner.BOTTOM_LEFT || corner == dev.zenith.feature.Screenshots.Corner.TOP_LEFT;
	}

	private static int x(int width) {
		return onLeft() ? 10 : width - WIDE - 10;
	}

	private static int y(int height) {
		var corner = dev.zenith.feature.Screenshots.corner();
		if (corner == dev.zenith.feature.Screenshots.Corner.TOP_LEFT || corner == dev.zenith.feature.Screenshots.Corner.TOP_RIGHT) {
			return 10 + (dev.zenith.feature.TopBar.atTop() ? dev.zenith.feature.TopBar.height() : 0);
		}
		return height - tall - FOOT - 36 - (dev.zenith.feature.TopBar.atBottom() ? dev.zenith.feature.TopBar.height() : 0);
	}

	private static void draw(GuiGraphicsExtractor g, boolean clickable) {
		if (!showing()) return;
		Font font = Minecraft.getInstance().font;
		long age = System.currentTimeMillis() - shownAt;
		// Slides in from the right, and back out at the end.
		float in = Math.min(1f, Math.min(age, SHOW - age) / 220f);
		int x = x(g.guiWidth()) + Math.round((1 - in) * (WIDE + 14)) * (onLeft() ? -1 : 1), y = y(g.guiHeight());
		Draw.round(g, x - 2, y - 2, WIDE + 4, tall + FOOT + 4, 5, 0xF0151821);
		g.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, x, y, 0f, 0f, WIDE, tall, WIDE, tall);
		String text = copied == null ? "Copying…" : copied ? "✔ Copied to clipboard" : "✖ Couldn't copy it";
		if (clickable && Boolean.TRUE.equals(copied)) text = "✔ Copied · click to open";
		Draw.textCentered(g, font, text, x + WIDE / 2, y + tall + 3, copied == null ? Theme.MUTED : copied ? 0xFF5CF08A : 0xFFFF5C5C);
	}
}
