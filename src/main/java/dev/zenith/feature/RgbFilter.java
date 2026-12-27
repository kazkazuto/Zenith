package dev.zenith.feature;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.zenith.Zenith;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.IntSetting;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import java.awt.Color;

/** A single translucent, smoothly interpolated rainbow across the gameplay viewport. */
public final class RgbFilter extends Feature {
	private static RgbFilter instance;
	private final IntSetting opacity = add(new IntSetting("opacity", "Opacity", "Strength of the screen tint.", 18, 1, 70, "%"));
	private final IntSetting speed = add(new IntSetting("speed", "Cycle speed", "100% makes one color cycle every eight seconds.", 100, 10, 400, "%"));
	private final BoolSetting bass = DopamineBass.SUPPORTED ? add(new BoolSetting("bass", "Bass sync",
			"Pulse the tint with bass from your default Windows playback device, including game audio.", false)) : null;

	public RgbFilter() {
		super("rgbFilter", "Animated RGB Filter", "A moving rainbow tint across the whole game screen.", Category.VISUAL, false);
		instance = this;
	}

	static boolean syncing() {
		return instance != null && instance.enabled() && instance.bass != null && instance.bass.on();
	}

	@Override public void init() {
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(Zenith.ID, "rgb_filter"), (g, delta) -> {
			if (!enabled() || Minecraft.getInstance().options.hideGui) return;
			float pulse = syncing() ? DopamineBass.level() : 0;
			float phase = (Util.getMillis() % 800000L) * speed.get() % 800000L / 800000f;
			int alpha = Math.round(2.55f * opacity.get() * (1 + .35f * pulse));
			g.guiRenderState.addGuiElement(new Tint(new ScreenRectangle(0, 0, g.guiWidth(), g.guiHeight()), phase, alpha));
		});
	}

	private record Tint(ScreenRectangle bounds, float phase, int alpha) implements GuiElementRenderState {
		@Override public RenderPipeline pipeline() { return RenderPipelines.GUI; }
		@Override public TextureSetup textureSetup() { return TextureSetup.noTexture(); }
		@Override public ScreenRectangle scissorArea() { return null; }

		private int color(int step) {
			return alpha << 24 | (Color.HSBtoRGB(phase + step / 24f, .92f, 1) & 0xffffff);
		}

		@Override public void buildVertices(VertexConsumer out) {
			float dx = bounds.width() / 16f, dy = bounds.height() / 8f;
			for (int y = 0; y < 8; y++) {
				for (int x = 0; x < 16; x++) {
					int mid = color(x+y+1);
					out.addVertex(x*dx, y*dy, 0).setColor(color(x+y));
					out.addVertex(x*dx, (y+1)*dy, 0).setColor(mid);
					out.addVertex((x+1)*dx, (y+1)*dy, 0).setColor(color(x+y+2));
					out.addVertex((x+1)*dx, y*dy, 0).setColor(mid);
				}
			}
		}
	}
}
