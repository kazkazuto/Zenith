package dev.zenith.feature.clip;

import com.mojang.blaze3d.platform.NativeImage;
import dev.zenith.Zenith;
import dev.zenith.ui.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

import java.io.InputStream;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** What the clip pages share: the frosted panel, buttons, one text box, scrolling, and pictures read in the background. */
abstract class ClipPage extends Screen {
	private record Hit(int x, int y, int w, int h, Runnable press) {
	}

	/** A picture from disk; no width until it is read. */
	static final class Picture {
		Identifier id;
		int width, height;
		private volatile boolean gone, failed;
	}

	private final Screen back;
	private final List<Hit> hits = new ArrayList<>();
	private final LinkedHashMap<Path, Picture> pictures = new LinkedHashMap<>(32, .75f, true);
	private static final ExecutorService LOADER = Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("Zenith clip pictures").factory());
	final int most;
	int mx, my, px, py, pw, ph;
	/** The scrolled part: how far, and how far it can go. */
	int scroll, limit;
	String tip;
	TextField typing;

	ClipPage(String title, Screen back, int most) {
		super(Component.literal(title));
		this.back = back;
		this.most = most;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int x, int y, float tick) {
		if (minecraft.level == null) super.extractBackground(g, x, y, tick);
	}

	@Override
	public void onClose() {
		minecraft.setScreen(back);
	}

	@Override
	public void removed() {
		FriendsScreen.unfrost();
		pictures.values().forEach(this::release);
		pictures.clear();
		super.removed();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
		Theme.refresh();
		mx = mouseX;
		my = mouseY;
		hits.clear();
		tip = null;
		pw = Math.min(width - 12, most);
		ph = Math.min(height - 12, 366);
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		Draw.rect(g, 0, 0, width, height, 0x69030813);
		FriendsScreen.panel(g, px, py, pw, ph);
		draw(g, px + 9, py + 7, pw - 18, py + ph - 8);
		if (tip != null) Draw.tooltip(g, font, tip, mx, my, width, height);
	}

	/** Draws everything inside the panel. */
	abstract void draw(GuiGraphicsExtractor g, int x, int y, int w, int bottom);

	void hit(int x, int y, int w, int h, Runnable press) {
		hits.add(new Hit(x, y, w, h, press));
	}

	boolean over(int x, int y, int w, int h) {
		return Draw.inside(mx, my, x, y, w, h);
	}

	/** A button as wide as its words; returns its width with the gap after it. */
	int button(GuiGraphicsExtractor g, int x, int y, String label, boolean strong, String hint, Runnable press) {
		int w = font.width(label) + 12;
		button(g, x, y, w, label, strong, hint, press);
		return w + 4;
	}

	void button(GuiGraphicsExtractor g, int x, int y, int w, String label, boolean strong, String hint, Runnable press) {
		boolean over = press != null && over(x, y, w, 16);
		Draw.round(g, x, y, w, 16, 5, strong ? FriendsScreen.accent(x, y) : over ? 0x45FFFFFF : 0x6607101E);
		Draw.textCentered(g, font, Draw.fit(font, label, w - 4), x + w / 2, y + 4, press == null ? Theme.FAINT : strong ? 0xFF101424 : Theme.TEXT);
		if (over && hint != null) tip = hint;
		if (press != null) hit(x, y, w, 16, press);
	}

	int section(GuiGraphicsExtractor g, String title, int x, int y, int w) {
		Draw.text(g, font, title, x, y + 4, FriendsScreen.accent(x, y));
		Draw.rect(g, x + font.width(title) + 6, y + 8, w - font.width(title) - 6, 1, 0x38FFFFFF);
		return y + 19;
	}

	/** Words over as many lines as they need; returns where the next thing goes. */
	int words(GuiGraphicsExtractor g, String text, int x, int y, int w, int color) {
		for (String line : Draw.wrap(font, text, w)) {
			Draw.text(g, font, line, x, y, color);
			y += 11;
		}
		return y;
	}

	void box(GuiGraphicsExtractor g, TextField field, String empty, int x, int y, int w) {
		boolean on = typing == field;
		Draw.round(g, x, y, w, 16, 5, 0x80060A14);
		if (on) Draw.roundOutline(g, x, y, w, 16, 5, FriendsScreen.accent(x, y));
		if (field.isEmpty() && !on) Draw.text(g, font, Draw.fit(font, empty, w - 10), x + 5, y + 4, Theme.FAINT);
		else field.draw(g, font, x + 5, y + 4, w - 10, Theme.TEXT, on);
		hit(x, y, w, 16, () -> {
			typing = field;
			field.click(font, x + 5, w - 10, mx, TextField.shiftHeld());
		});
	}

	/** Pictures are read once, away from the game thread, and the oldest are let go. */
	Picture picture(Path file) {
		Picture p = pictures.get(file);
		if (p == null) {
			Picture made = p = new Picture();
			pictures.put(file, made);
			while (pictures.size() > 90) release(pictures.pollFirstEntry().getValue());
			LOADER.execute(() -> {
				if (made.gone) return;
				try (InputStream in = Files.newInputStream(file)) {
					NativeImage image = NativeImage.read(in);
					minecraft.execute(() -> {
						if (made.gone) {
							image.close();
							return;
						}
						made.id = Identifier.fromNamespaceAndPath(Zenith.ID, "clip/" + System.identityHashCode(made));
						minecraft.getTextureManager().register(made.id, new DynamicTexture(() -> "zenith clip", image));
						made.width = image.getWidth();
						made.height = image.getHeight();
					});
				} catch (Exception e) {
					made.failed = true;
				}
			});
		}
		return p;
	}

	void forget(Path file) {
		Picture p = pictures.remove(file);
		if (p != null) release(p);
	}

	private void release(Picture p) {
		p.gone = true;
		if (p.width > 0) minecraft.getTextureManager().release(p.id);
	}

	void picture(GuiGraphicsExtractor g, Path file, int x, int y, int w, int h) {
		Picture p = picture(file);
		Draw.rect(g, x, y, w, h, 0xFF05070D);
		if (p.width == 0) {
			Draw.textCentered(g, font, p.failed ? "No picture" : "…", x + w / 2, y + h / 2 - 4, Theme.FAINT);
			return;
		}
		float fit = Math.min(w / (float) p.width, h / (float) p.height);
		int dw = Math.max(1, Math.round(p.width * fit)), dh = Math.max(1, Math.round(p.height * fit));
		g.blit(RenderPipelines.GUI_TEXTURED, p.id, x + (w - dw) / 2, y + (h - dh) / 2, 0f, 0f, dw, dh, dw, dh);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
		mx = (int) event.x();
		my = (int) event.y();
		typing = null;
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit h = hits.get(i);
			if (!Draw.inside(event.x(), event.y(), h.x, h.y, h.w, h.h)) continue;
			h.press.run();
			return true;
		}
		return super.mouseClicked(event, twice);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		scroll = Math.clamp(scroll - Math.round(dy * 24), 0, limit);
		return true;
	}

	/** Enter in a text box. */
	void entered() {
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (typing != null) {
			if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
				typing = null;
				return true;
			}
			if (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER) {
				entered();
				return true;
			}
			if (typing.key(event)) return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (typing == null) return super.charTyped(event);
		String typed = event.codepointAsString();
		if (typed.codePointAt(0) >= 32 && typed.indexOf('§') < 0) typing.type(typed);
		return true;
	}
}
