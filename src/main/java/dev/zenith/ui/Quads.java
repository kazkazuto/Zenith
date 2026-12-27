package dev.zenith.ui;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

import java.util.Arrays;

/**
 * A handful of flat rectangles handed to the game as one thing to draw. The game checks everything it's handed against
 * everything else on screen to get the layers right, so a rounded box made of twenty separate strips costs far more than
 * one made of the same twenty strips together.
 */
public final class Quads {
	private int[] data;
	private boolean shared;

	public Quads() {
		this(16);
	}

	public Quads(int capacity) {
		data = new int[5 * Math.max(1, capacity)];
	}
	private int size;
	private int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE;

	/** The same arguments as {@code fill}: two corners and a color. */
	public Quads add(int x0, int y0, int x1, int y1, int color) {
		if (x1 <= x0 || y1 <= y0 || (color >>> 24) == 0) return this;
		// GuiRenderState reads the data later. Copy only when appending after submission.
		if (shared || size == data.length) {
			data = Arrays.copyOf(data, size == data.length ? size * 2 : data.length);
			shared = false;
		}
		data[size++] = x0;
		data[size++] = y0;
		data[size++] = x1;
		data[size++] = y1;
		data[size++] = color;
		minX = Math.min(minX, x0);
		minY = Math.min(minY, y0);
		maxX = Math.max(maxX, x1);
		maxY = Math.max(maxY, y1);
		return this;
	}

	public void draw(GuiGraphicsExtractor g) {
		if (size == 0) return;
		Matrix3x2f pose = new Matrix3x2f(g.pose());
		ScreenRectangle scissor = g.scissorStack.peek();
		ScreenRectangle bounds = new ScreenRectangle(minX, minY, maxX - minX, maxY - minY).transformMaxBounds(pose);
		if (scissor != null) bounds = scissor.intersection(bounds);
		if (bounds == null) return;
		shared = true;
		g.guiRenderState.addGuiElement(new Batch(pose, data, size, scissor, bounds));
	}

	private record Batch(Matrix3x2fc pose, int[] data, int size, ScreenRectangle scissorArea, ScreenRectangle bounds) implements GuiElementRenderState {
		@Override
		public void buildVertices(VertexConsumer out) {
			for (int i = 0; i < size; i += 5) {
				int x0 = data[i], y0 = data[i + 1], x1 = data[i + 2], y1 = data[i + 3], color = data[i + 4];
				out.addVertexWith2DPose(pose, x0, y0).setColor(color);
				out.addVertexWith2DPose(pose, x0, y1).setColor(color);
				out.addVertexWith2DPose(pose, x1, y1).setColor(color);
				out.addVertexWith2DPose(pose, x1, y0).setColor(color);
			}
		}

		@Override
		public RenderPipeline pipeline() {
			return RenderPipelines.GUI;
		}

		@Override
		public TextureSetup textureSetup() {
			return TextureSetup.noTexture();
		}
	}
}
