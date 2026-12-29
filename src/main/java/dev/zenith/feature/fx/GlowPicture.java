package dev.zenith.feature.fx;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.zenith.Config;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;
import org.joml.Vector3f;

/** A cosmetic on its own, moving, inside a box on a menu. */
public final class GlowPicture {
	private GlowPicture() {
	}

	/** {@code yaw} is the side it's seen from, in degrees: 0 from the front, 180 from behind. */
	public static void draw(GuiGraphicsExtractor g, Effects.Style style, Config.Fx fx, int x, int y, int w, int h, double time, double yaw) {
		double a = Math.toRadians(yaw), p = Math.toRadians(style.slot() == Effects.Slot.BACK ? 4 : 14), sin = Math.sin(a), cos = Math.cos(a);
		Vector3f right = new Vector3f((float) -cos, 0, (float) sin);
		Vector3f up = new Vector3f((float) (-sin * Math.sin(p)), (float) Math.cos(p), (float) (-cos * Math.sin(p)));
		Vector3f into = new Vector3f((float) (-sin * Math.cos(p)), (float) -Math.sin(p), (float) (-cos * Math.cos(p)));
		// The middle of what's drawn, and how many blocks fit.
		double middle, blocks;
		switch (style.slot()) {
			case HEAD -> {
				middle = 1.62 + (style.lift() > 0.7 ? 0.55 : 0.42);
				blocks = style.lift() > 0.7 ? 1.75 : 1.35;
			}
			case BACK -> {
				middle = 1.3;
				blocks = 2.85;
			}
			default -> {
				middle = 0.95;
				blocks = 2.5;
			}
		}
		Glow glow = new Glow(fx, time, 0.5, right, up, into, true);
		if (Effects.cape(style.id()) && Config.get().fxWavy) glow.cloth = dev.zenith.cape.WaveyCloth.breeze(22, time, Config.get().fxWave);
		Effects.draw(style, fx, glow, 1.62);
		put(g, glow, x, y, w, h, middle, blocks, p);
	}

	/** Whatever {@code draw} makes, standing on the ground, with {@code middle} blocks up in the center and {@code blocks} fitting across. */
	public static void draw(GuiGraphicsExtractor g, Config.Fx fx, int x, int y, int w, int h, double time, double detail, double yaw, double middle, double blocks, java.util.function.Consumer<Glow> draw) {
		double a = Math.toRadians(yaw), p = Math.toRadians(12), sin = Math.sin(a), cos = Math.cos(a);
		Glow glow = new Glow(fx, time, detail, new Vector3f((float) -cos, 0, (float) sin), new Vector3f((float) (-sin * Math.sin(p)), (float) Math.cos(p), (float) (-cos * Math.sin(p))),
				new Vector3f((float) (sin * Math.cos(p)), (float) Math.sin(p), (float) (cos * Math.cos(p))), true);
		glow.toward = true;
		draw.accept(glow);
		put(g, glow, x, y, w, h, middle, blocks, p);
	}

	private static void put(GuiGraphicsExtractor g, Glow glow, int x, int y, int w, int h, double middle, double blocks, double p) {
		if (glow.count() == 0) return;
		int[] colors = new int[glow.count() * 4];
		double scale = Math.min(w, h) / blocks;
		float[] data = glow.flatten(x + w / 2.0, y + h / 2.0 + middle * Math.cos(p) * scale, scale, colors);
		Matrix3x2f pose = new Matrix3x2f(g.pose());
		ScreenRectangle scissor = new ScreenRectangle(x, y, w, h).transformMaxBounds(pose), outer = g.scissorStack.peek();
		if (outer != null) scissor = outer.intersection(scissor);
		if (scissor == null) return;
		GlowAtlas atlas = GlowAtlas.get();
		g.guiRenderState.addGuiElement(new Batch(pose, data, colors, scissor, scissor, TextureSetup.singleTexture(atlas.getTextureView(), GlowAtlas.smooth())));
	}

	private record Batch(Matrix3x2fc pose, float[] data, int[] colors, ScreenRectangle scissorArea, ScreenRectangle bounds, TextureSetup textureSetup) implements GuiElementRenderState {
		@Override
		public void buildVertices(VertexConsumer out) {
			for (int i = 0; i < colors.length; i++)
				out.addVertexWith2DPose(pose, data[i * 4], data[i * 4 + 1]).setUv(data[i * 4 + 2], data[i * 4 + 3]).setColor(colors[i]);
		}

		@Override
		public RenderPipeline pipeline() {
			return RenderPipelines.GUI_TEXTURED;
		}
	}
}
