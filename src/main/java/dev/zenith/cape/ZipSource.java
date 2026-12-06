package dev.zenith.cape;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * A .zcape file: a zip with meta.json (the name and each frame's time) and the frames as small JPEG pictures in
 * classic/0000.jpg... and long/0000.jpg... Kept as bytes and decoded when a frame is needed.
 */
final class ZipSource implements CapeSource {
	private final byte[][] classic, longer, thumbs;
	private final int[] ms, thumbWh;
	final String name;

	private ZipSource(byte[][] classic, byte[][] longer, byte[][] thumbs, int[] thumbWh, int[] ms, String name) {
		this.thumbs = thumbs;
		this.thumbWh = thumbWh;
		this.classic = classic;
		this.longer = longer;
		this.ms = ms;
		this.name = name;
	}

	static ZipSource read(byte[] zip) throws IOException {
		TreeMap<String, byte[]> classic = new TreeMap<>(), longer = new TreeMap<>(), thumbs = new TreeMap<>();
		String meta = null;
		try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
			for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
				byte[] data = in.readAllBytes();
				String n = e.getName();
				if (n.equals("meta.json")) meta = new String(data, StandardCharsets.UTF_8);
				else if (n.startsWith("classic/")) classic.put(n, data);
				else if (n.startsWith("long/")) longer.put(n, data);
				else if (n.startsWith("thumb/")) thumbs.put(n, data);
			}
		}
		if (meta == null || classic.isEmpty() || longer.size() != classic.size()) throw new IOException("not a cape file");
		JsonObject o = JsonParser.parseString(meta).getAsJsonObject();
		JsonArray d = o.getAsJsonArray("durations_ms");
		int[] ms = new int[classic.size()];
		for (int i = 0; i < ms.length; i++) ms[i] = d != null && i < d.size() ? Math.max(20, d.get(i).getAsInt()) : 100;
		int[] wh = null;
		JsonArray t = o.has("thumb") && o.get("thumb").isJsonArray() ? o.getAsJsonArray("thumb") : null;
		if (t != null && t.size() == 2 && thumbs.size() == classic.size()) wh = new int[]{t.get(0).getAsInt(), t.get(1).getAsInt()};
		return new ZipSource(classic.values().toArray(new byte[0][]), longer.values().toArray(new byte[0][]),
				wh == null ? null : thumbs.values().toArray(new byte[0][]), wh, ms,
				o.has("name") ? o.get("name").getAsString() : "");
	}

	@Override
	public int frames() {
		return ms.length;
	}

	@Override
	public int durationMs(int frame) {
		return ms[Math.floorMod(frame, ms.length)];
	}

	@Override
	public int[] frame(boolean longShape, int frame) {
		byte[] jpeg = (longShape ? longer : classic)[Math.floorMod(frame, ms.length)];
		return decode(jpeg, WIDTH, CapeSource.height(longShape));
	}

	@Override
	public int[] thumb(int frame) {
		if (thumbs == null) return null;
		return decode(thumbs[Math.floorMod(frame, ms.length)], thumbWh[0], thumbWh[1]);
	}

	@Override
	public int[] thumbSize() {
		return thumbWh;
	}

	/** Decodes a picture to ABGR pixels of the size given (nearest-neighbour if it came out another size). */
	static int[] decode(byte[] bytes, int w, int h) {
		ByteBuffer data = MemoryUtil.memAlloc(bytes.length);
		try (MemoryStack stack = MemoryStack.stackPush()) {
			data.put(bytes).flip();
			IntBuffer bw = stack.mallocInt(1), bh = stack.mallocInt(1), bc = stack.mallocInt(1);
			ByteBuffer img = STBImage.stbi_load_from_memory(data, bw, bh, bc, 4);
			if (img == null) return new int[w * h];
			try {
				int iw = bw.get(0), ih = bh.get(0);
				img.order(ByteOrder.nativeOrder());
				IntBuffer px = img.asIntBuffer();
				int[] out = new int[w * h];
				if (iw == w && ih == h) {
					px.get(out);
				} else {
					for (int y = 0; y < h; y++)
						for (int x = 0; x < w; x++) out[y * w + x] = px.get(Math.min(ih - 1, y * ih / h) * iw + Math.min(iw - 1, x * iw / w));
				}
				return out;
			} finally {
				STBImage.stbi_image_free(img);
			}
		} finally {
			MemoryUtil.memFree(data);
		}
	}
}
