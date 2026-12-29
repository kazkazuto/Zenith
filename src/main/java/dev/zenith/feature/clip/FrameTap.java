package dev.zenith.feature.clip;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.*;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.zenith.Zenith;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.opengl.*;
import org.lwjgl.system.MemoryStack;

import java.util.OptionalInt;

/**
 * Copies the finished frame, HUD and all, without waiting for the graphics card: it is shrunk and packed there, copied to
 * a buffer, and picked up a frame or two later once the card says it is done. With no free buffer the frame is skipped.
 */
public final class FrameTap {
	/** Takes finished frames on the game thread; false when it has no room. It must call {@link Frame#done} from any thread. */
	interface Sink {
		int width();
		int height();
		int fps();
		boolean take(Frame frame);
		void skipped();
	}

	/** A frame waiting to be read: NV12, top row first. */
	static final class Frame {
		final long time;
		final GpuBuffer.MappedView view;
		private final Slot slot;

		private Frame(long time, GpuBuffer.MappedView view, Slot slot) {
			this.time = time;
			this.view = view;
			this.slot = slot;
		}

		void done() {
			slot.read = true;
		}
	}

	private static final class Slot {
		GpuBuffer buffer;
		private GpuTexture packed;
		private GpuTextureView packedView;
		GpuBuffer.MappedView view;
		boolean busy;
		volatile boolean read;

		void close() {
			buffer.close();
			packedView.close();
			packed.close();
		}
	}

	private static final int SLOTS = 5, INFO = 32;
	private static final RenderPipeline PACK = pipeline("clip_frame", false), TOAST = pipeline("clip_toast", true);

	private static volatile Sink sink;
	private static Sink using;
	private static Slot[] slots = {};
	private static GpuBuffer info, toastInfo;
	private static long nextAt;
	private static boolean broken;
	/** How long the game thread spent here, for the owner's test. */
	static volatile long spentNanos;
	/** Frames shown so far, for that test. */
	static volatile long shown;

	private static NativeImage toastImage;
	private static GpuTexture toast;
	private static GpuTextureView toastView;
	private static long toastAt;
	private static final long TOAST_MS = 2600, FADE_MS = 220;

	private FrameTap() {
	}

	private static RenderPipeline pipeline(String shader, boolean blend) {
		var builder = RenderPipeline.builder().withLocation(Identifier.fromNamespaceAndPath(Zenith.ID, "pipeline/" + shader))
				.withVertexShader("core/screenquad").withFragmentShader(Identifier.fromNamespaceAndPath(Zenith.ID, "core/" + shader))
				.withSampler("InSampler").withUniform("ClipInfo", UniformType.UNIFORM_BUFFER)
				.withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES);
		if (blend) builder.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT));
		return builder.build();
	}

	/** Where frames go from now on, or null to stop. */
	static void to(Sink next) {
		sink = next;
	}

	/** Shows a small picture in the top right corner, drawn after the copy so a clip never has it. */
	static void toast(NativeImage image) {
		if (toastImage != null) toastImage.close();
		toastImage = image;
	}

	/** Called when a frame is finished, just before it goes to the window. */
	public static void frame(RenderTarget target) {
		shown++;
		Sink now = sink;
		if (now == null && using == null && toastImage == null && toast == null || broken) return;
		long began = System.nanoTime();
		try {
			if (now != using) {
				release();
				using = now;
				nextAt = 0;
			}
			if (now != null) {
				copy(target, now, began);
				spentNanos += System.nanoTime() - began;
			}
			drawToast(target);
		} catch (RuntimeException e) {
			broken = true;
			sink = null;
			Zenith.LOG.error("Clips can't copy the screen here", e);
			ClipThat.failed("Clips can't copy the screen on this graphics card");
		}
	}

	private static void copy(RenderTarget target, Sink to, long time) {
		for (Slot s : slots) {
			if (!s.read) continue;
			s.view.close();
			s.view = null;
			s.read = false;
			s.busy = false;
		}
		if (time < nextAt) return;
		long step = 1_000_000_000L / to.fps();
		// Keeps an even beat, starting over after a hitch instead of rushing to catch up.
		nextAt = nextAt == 0 || time - nextAt > step ? time + step : nextAt + step;
		int w = to.width(), h = to.height();
		var device = RenderSystem.getDevice();
		if (slots.length == 0) {
			info = device.createBuffer(() -> "Zenith clip info", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, INFO);
			slots = new Slot[SLOTS];
			for (int i = 0; i < SLOTS; i++) {
				slots[i] = new Slot();
				slots[i].packed = device.createTexture("Zenith clip frame", GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_COPY_SRC, TextureFormat.RGBA8, w / 4, h * 3 / 2, 1, 1);
				slots[i].packedView = device.createTextureView(slots[i].packed);
				slots[i].buffer = device.createBuffer(() -> "Zenith clip copy", GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST, (long) w * h * 3 / 2);
			}
		}
		Slot free = null;
		for (Slot s : slots) if (!s.busy) free = s;
		if (free == null) {
			to.skipped();
			return;
		}
		// Black bars where the window's shape and the video's differ.
		float shape = (float) target.width / target.height, video = (float) w / h;
		float sx = Math.min(1, shape / video), sy = Math.min(1, video / shape);
		pass(PACK, free.packedView, target.getColorTextureView(), FilterMode.LINEAR, info, w, h, (1 - sx) / 2, (1 - sy) / 2, 1 / sx, 1 / sy, 0, 0, 0, 0);
		Slot slot = free;
		slot.busy = true;
		Runnable landed = () -> {
			if (slot.buffer.isClosed()) return;
			slot.view = RenderSystem.getDevice().createCommandEncoder().mapBuffer(slot.buffer, true, false);
			Frame frame = new Frame(time, slot.view, slot);
			if (sink != to || !to.take(frame)) {
				frame.done();
				if (sink == to) to.skipped();
			}
		};
		// Asking for the pixels of a picture that is still being drawn holds the game up until it is, so that waits for a fence.
		RenderSystem.queueFencedTask(() -> {
			if (slot.buffer.isClosed()) return;
			long since = System.nanoTime();
			if (slot.packed instanceof com.mojang.blaze3d.opengl.GlTexture from && slot.buffer instanceof com.mojang.blaze3d.opengl.GlBuffer into) {
				direct(from.glId(), into.handle, w / 4, h * 3 / 2);
				RenderSystem.queueFencedTask(landed);
			} else RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(slot.packed, slot.buffer, 0L, landed, 0);
			spentNanos += System.nanoTime() - since;
		});
	}

	private static int readFrom;

	/** The game's own copy asks the driver for errors, which makes it wait for the graphics card. This one doesn't. */
	private static void direct(int texture, int buffer, int w, int h) {
		if (readFrom == 0) readFrom = GlStateManager.glGenFramebuffers();
		int old = GlStateManager.getFrameBuffer(GL30.GL_READ_FRAMEBUFFER);
		GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFrom);
		GlStateManager._glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, texture, 0);
		GlStateManager._glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, buffer);
		GlStateManager._pixelStore(GL11.GL_PACK_ROW_LENGTH, 0);
		GL11.glReadPixels(0, 0, w, h, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, 0L);
		GlStateManager._glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, 0);
		GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, old);
	}

	private static void pass(RenderPipeline pipeline, GpuTextureView into, GpuTextureView from, FilterMode filter, GpuBuffer uniforms,
							 float a, float b, float x, float y, float z, float w, int sx, int sy, int sw, int sh) {
		var encoder = RenderSystem.getDevice().createCommandEncoder();
		try (MemoryStack stack = MemoryStack.stackPush()) {
			encoder.writeToBuffer(uniforms.slice(), Std140Builder.onStack(stack, INFO).putVec4(a, b, 0, 0).putVec4(x, y, z, w).get());
		}
		try (var pass = encoder.createRenderPass(() -> "Zenith clip", into, OptionalInt.empty())) {
			pass.setPipeline(pipeline);
			pass.setUniform("ClipInfo", uniforms);
			pass.bindTexture("InSampler", from, RenderSystem.getSamplerCache().getClampToEdge(filter));
			if (sw > 0) pass.enableScissor(sx, sy, sw, sh);
			pass.draw(0, 3);
		}
	}

	private static void drawToast(RenderTarget target) {
		var device = RenderSystem.getDevice();
		if (toastImage != null) {
			dropToast();
			toast = device.createTexture("Zenith clip toast", GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST, TextureFormat.RGBA8, toastImage.getWidth(), toastImage.getHeight(), 1, 1);
			toastView = device.createTextureView(toast);
			device.createCommandEncoder().writeToTexture(toast, toastImage);
			if (toastInfo == null) toastInfo = device.createBuffer(() -> "Zenith clip toast info", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, INFO);
			toastImage.close();
			toastImage = null;
			toastAt = System.currentTimeMillis();
		}
		if (toast == null) return;
		long age = System.currentTimeMillis() - toastAt;
		if (age >= TOAST_MS) {
			dropToast();
			return;
		}
		float in = Math.clamp(age / (float) FADE_MS, 0, 1), out = Math.clamp((TOAST_MS - age) / (float) FADE_MS, 0, 1), shown = Math.min(in, out);
		int w = toast.getWidth(0), h = toast.getHeight(0), scale = Minecraft.getInstance().getWindow().getGuiScale();
		int x = target.width - w - 8 * scale, y = target.height - h - Math.round(8 * scale * (1 - (1 - in) * (1 - in)));
		int x0 = Math.max(0, x), y0 = Math.max(0, y), x1 = Math.min(target.width, x + w), y1 = Math.min(target.height, y + h);
		if (x1 <= x0 || y1 <= y0) return;
		pass(TOAST, target.getColorTextureView(), toastView, FilterMode.NEAREST, toastInfo, target.width, target.height, x, y, shown, 0, x0, y0, x1 - x0, y1 - y0);
	}

	private static void dropToast() {
		if (toast == null) return;
		toastView.close();
		toast.close();
		toast = null;
	}

	private static void release() {
		for (Slot s : slots) {
			// The writer may still be reading this one; its memory goes once it has finished.
			if (s.view != null && !s.read) {
				Slot late = s;
				Thread.ofVirtual().start(() -> {
					try {
						for (int i = 0; i < 200 && !late.read; i++) Thread.sleep(10);
					} catch (InterruptedException ignored) {
					}
					Minecraft.getInstance().execute(() -> {
						late.view.close();
						late.close();
					});
				});
				continue;
			}
			if (s.view != null) s.view.close();
			s.close();
		}
		slots = new Slot[0];
		if (info != null) info.close();
		info = null;
	}
}
