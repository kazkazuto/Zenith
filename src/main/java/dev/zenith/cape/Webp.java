package dev.zenith.cape;

import java.io.IOException;

/**
 * A reader for lossless WebP (VP8L) pictures, which the game can't open itself. Only the single still picture form is
 * handled: that is what the Lunar cloak files are (animations are frames stacked into one tall picture).
 */
final class Webp {
	record Image(int width, int height, int[] argb) {
	}

	private static final int[] ORDER = {17, 18, 0, 1, 2, 3, 4, 5, 16, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15};
	/** Short distance codes: the high four bits are rows up, the low four are 8 minus the columns across. */
	private static final int[] PLANE = {
			0x18, 0x07, 0x17, 0x19, 0x28, 0x06, 0x27, 0x29, 0x16, 0x1a, 0x26, 0x2a, 0x38, 0x05, 0x37, 0x39, 0x15, 0x1b, 0x36, 0x3a,
			0x25, 0x2b, 0x48, 0x04, 0x47, 0x49, 0x14, 0x1c, 0x35, 0x3b, 0x46, 0x4a, 0x24, 0x2c, 0x58, 0x45, 0x4b, 0x34, 0x3c, 0x03,
			0x57, 0x59, 0x13, 0x1d, 0x56, 0x5a, 0x23, 0x2d, 0x44, 0x4c, 0x55, 0x5b, 0x33, 0x3d, 0x68, 0x02, 0x67, 0x69, 0x12, 0x1e,
			0x66, 0x6a, 0x22, 0x2e, 0x54, 0x5c, 0x43, 0x4d, 0x65, 0x6b, 0x32, 0x3e, 0x78, 0x01, 0x77, 0x79, 0x53, 0x5d, 0x11, 0x1f,
			0x64, 0x6c, 0x42, 0x4e, 0x76, 0x7a, 0x21, 0x2f, 0x75, 0x7b, 0x31, 0x3f, 0x63, 0x6d, 0x52, 0x5e, 0x00, 0x74, 0x7c, 0x41,
			0x4f, 0x10, 0x20, 0x62, 0x6e, 0x30, 0x73, 0x7d, 0x51, 0x5f, 0x40, 0x72, 0x7e, 0x61, 0x6f, 0x50, 0x71, 0x7f, 0x60, 0x70};
	/** No cape file is anywhere near this many pixels; a file that claims more is broken. */
	private static final int MAX_PIXELS = 40_000_000;

	private final byte[] data;
	private int pos;
	private long bits;
	private int count;

	private Webp(byte[] data, int start) {
		this.data = data;
		this.pos = start;
	}

	static Image decode(byte[] file) throws IOException {
		if (file.length < 25 || file[0] != 'R' || file[8] != 'W' || file[12] != 'V' || file[13] != 'P' || file[14] != '8' || file[15] != 'L' || file[20] != 0x2F) {
			throw new IOException("Not a lossless WebP picture");
		}
		try {
			Webp r = new Webp(file, 21);
			int w = r.read(14) + 1, h = r.read(14) + 1;
			r.read(4);
			if ((long) w * h > MAX_PIXELS) throw new IOException("Picture too big");
			return new Image(w, h, r.picture(w, h));
		} catch (RuntimeException e) {
			throw new IOException("Damaged WebP picture", e);
		}
	}

	// ------------------------------------------------------------------ bits

	private void fill() {
		while (count <= 56 && pos < data.length) {
			bits |= (long) (data[pos++] & 0xFF) << count;
			count += 8;
		}
	}

	private int read(int n) {
		if (count < n) fill();
		int v = (int) (bits & ((1L << n) - 1));
		drop(n);
		return v;
	}

	private void drop(int n) {
		bits >>>= n;
		count -= n;
		// Reading past the end (a cut-off file) has to stop rather than run on over zeros.
		if (count < 0) throw new IllegalStateException("Ran out of data");
	}

	// ------------------------------------------------------------------ prefix codes

	private static final class Code {
		private static final int ROOT = 9;
		/** symbol << 4 | length, for codes of up to ROOT bits; -1 for longer ones. */
		int[] table;
		final int[] perLength = new int[16];
		int[] sorted;
		int only = -1;

		Code(int[] lengths) {
			int used = 0, last = 0;
			for (int s = 0; s < lengths.length; s++) {
				if (lengths[s] == 0) continue;
				perLength[lengths[s]]++;
				used++;
				last = s;
			}
			if (used <= 1) {
				only = last;
				return;
			}
			int[] offset = new int[16], next = new int[16];
			for (int l = 1, code = 0; l < 16; l++) {
				code = (code + perLength[l - 1]) << 1;
				next[l] = code;
				if (l < 15) offset[l + 1] = offset[l] + perLength[l];
			}
			sorted = new int[used];
			table = new int[1 << ROOT];
			java.util.Arrays.fill(table, -1);
			for (int s = 0; s < lengths.length; s++) {
				int l = lengths[s];
				if (l == 0) continue;
				sorted[offset[l]++] = s;
				int code = next[l]++;
				if (l > ROOT) continue;
				int reversed = Integer.reverse(code) >>> (32 - l);
				for (int i = reversed; i < 1 << ROOT; i += 1 << l) table[i] = s << 4 | l;
			}
		}
	}

	private int symbol(Code c) {
		if (c.only >= 0) return c.only;
		if (count < 15) fill();
		int e = c.table[(int) (bits & ((1 << Code.ROOT) - 1))];
		if (e >= 0) {
			drop(e & 15);
			return e >>> 4;
		}
		int code = 0, first = 0, index = 0;
		for (int l = 1; l < 16; l++) {
			code |= read(1);
			int n = c.perLength[l];
			if (code - first < n) return c.sorted[index + code - first];
			index += n;
			first = (first + n) << 1;
			code <<= 1;
		}
		throw new IllegalStateException("Bad code");
	}

	private Code readCode(int alphabet) {
		int[] lengths = new int[alphabet];
		if (read(1) == 1) {
			int n = read(1) + 1;
			int first = read(read(1) == 1 ? 8 : 1);
			lengths[first] = 1;
			if (n == 2) lengths[read(8)] = 1;
			return new Code(lengths);
		}
		int[] meta = new int[19];
		int n = read(4) + 4;
		for (int i = 0; i < n; i++) meta[ORDER[i]] = read(3);
		Code lengthCode = new Code(meta);
		int max = alphabet;
		if (read(1) == 1) {
			int nbits = 2 + 2 * read(3);
			max = 2 + read(nbits);
		}
		int previous = 8;
		for (int s = 0; s < alphabet && max-- > 0; ) {
			int code = symbol(lengthCode);
			if (code < 16) {
				lengths[s++] = code;
				if (code != 0) previous = code;
				continue;
			}
			int repeat = code == 16 ? 3 + read(2) : code == 17 ? 3 + read(3) : 11 + read(7);
			int value = code == 16 ? previous : 0;
			while (repeat-- > 0) lengths[s++] = value;
		}
		return new Code(lengths);
	}

	// ------------------------------------------------------------------ pixels

	private record Transform(int type, int blockBits, int width, int[] data) {
	}

	private int[] picture(int width, int height) {
		java.util.ArrayList<Transform> transforms = new java.util.ArrayList<>();
		int w = width;
		while (read(1) == 1) {
			int type = read(2);
			if (type == 0 || type == 1) {
				int b = read(3) + 2;
				int[] blocks = pixels(blocksFor(w, b), blocksFor(height, b), false);
				transforms.add(new Transform(type, b, w, blocks));
			} else if (type == 2) {
				transforms.add(new Transform(type, 0, w, null));
			} else {
				int size = read(8) + 1;
				int[] table = pixels(size, 1, false);
				for (int i = 1; i < size; i++) table[i] = add(table[i], table[i - 1]);
				int b = size > 16 ? 0 : size > 4 ? 1 : size > 2 ? 2 : 3;
				transforms.add(new Transform(type, b, w, table));
				w = blocksFor(w, b);
			}
			if (transforms.size() > 4) throw new IllegalStateException("Too many transforms");
		}
		int[] px = pixels(w, height, true);
		for (int i = transforms.size() - 1; i >= 0; i--) px = undo(transforms.get(i), px, height);
		return px;
	}

	private static int blocksFor(int size, int b) {
		return (size + (1 << b) - 1) >>> b;
	}

	/** One coded picture: the main one, or one of the small ones that describe how to read it. */
	private int[] pixels(int width, int height, boolean main) {
		int cacheBits = 0;
		if (read(1) == 1) {
			cacheBits = read(4);
			if (cacheBits < 1 || cacheBits > 11) throw new IllegalStateException("Bad color cache");
		}
		int blockBits = 0, blocksWide = 0, groups = 1;
		int[] meta = null;
		if (main && read(1) == 1) {
			blockBits = read(3) + 2;
			blocksWide = blocksFor(width, blockBits);
			meta = pixels(blocksWide, blocksFor(height, blockBits), false);
			for (int i = 0; i < meta.length; i++) {
				meta[i] = (meta[i] >>> 8) & 0xFFFF;
				groups = Math.max(groups, meta[i] + 1);
			}
		}
		int cacheSize = cacheBits == 0 ? 0 : 1 << cacheBits;
		Code[][] codes = new Code[groups][];
		for (int i = 0; i < groups; i++) {
			codes[i] = new Code[]{readCode(280 + cacheSize), readCode(256), readCode(256), readCode(256), readCode(40)};
		}
		int[] cache = cacheSize == 0 ? null : new int[cacheSize];
		int[] out = new int[width * height];
		int total = out.length, at = 0, x = 0, y = 0;
		while (at < total) {
			Code[] c = codes[meta == null ? 0 : meta[(y >>> blockBits) * blocksWide + (x >>> blockBits)]];
			int s = symbol(c[0]);
			int n = 1;
			if (s < 256) {
				int red = symbol(c[1]), blue = symbol(c[2]), alpha = symbol(c[3]);
				out[at] = alpha << 24 | red << 16 | s << 8 | blue;
				if (cache != null) cache[(0x1e35a7bd * out[at]) >>> (32 - cacheBits)] = out[at];
				at++;
			} else if (s < 280) {
				n = value(s - 256);
				int d = value(symbol(c[4]));
				if (d > 120) d -= 120;
				else {
					int p = PLANE[d - 1];
					d = Math.max(1, (p >> 4) * width + 8 - (p & 15));
				}
				for (int i = 0; i < n; i++, at++) {
					out[at] = out[at - d];
					if (cache != null) cache[(0x1e35a7bd * out[at]) >>> (32 - cacheBits)] = out[at];
				}
			} else {
				out[at] = cache[s - 280];
				cache[(0x1e35a7bd * out[at]) >>> (32 - cacheBits)] = out[at];
				at++;
			}
			x += n;
			while (x >= width) {
				x -= width;
				y++;
			}
		}
		return out;
	}

	private int value(int prefix) {
		if (prefix < 4) return prefix + 1;
		int extra = (prefix - 2) >> 1;
		return ((2 + (prefix & 1)) << extra) + read(extra) + 1;
	}

	// ------------------------------------------------------------------ undoing the transforms

	private static int[] undo(Transform t, int[] px, int height) {
		int w = t.width;
		if (t.type == 2) {
			for (int i = 0; i < px.length; i++) {
				int p = px[i], g = (p >> 8) & 0xFF;
				px[i] = p & 0xFF00FF00 | (((p >> 16) + g) & 0xFF) << 16 | ((p + g) & 0xFF);
			}
			return px;
		}
		if (t.type == 1) {
			int wide = blocksFor(w, t.blockBits);
			for (int y = 0, i = 0; y < height; y++) {
				for (int x = 0; x < w; x++, i++) {
					int m = t.data[(y >>> t.blockBits) * wide + (x >>> t.blockBits)];
					int p = px[i];
					byte green = (byte) (p >> 8);
					int red = (p >> 16) & 0xFF, blue = p & 0xFF;
					red = (red + (((byte) m * green) >> 5)) & 0xFF;
					blue = (blue + (((byte) (m >> 8) * green) >> 5) + (((byte) (m >> 16) * (byte) red) >> 5)) & 0xFF;
					px[i] = p & 0xFF00FF00 | red << 16 | blue;
				}
			}
			return px;
		}
		if (t.type == 3) {
			int[] out = new int[w * height];
			int packed = blocksFor(w, t.blockBits), each = 8 >> t.blockBits, mask = (1 << each) - 1, perByte = (1 << t.blockBits) - 1;
			for (int y = 0; y < height; y++) {
				for (int x = 0; x < w; x++) {
					int index = (px[y * packed + (x >>> t.blockBits)] >> 8) & 0xFF;
					if (t.blockBits > 0) index = (index >> ((x & perByte) * each)) & mask;
					out[y * w + x] = index < t.data.length ? t.data[index] : 0;
				}
			}
			return out;
		}
		int wide = blocksFor(w, t.blockBits);
		px[0] = add(px[0], 0xFF000000);
		for (int x = 1; x < w; x++) px[x] = add(px[x], px[x - 1]);
		for (int y = 1; y < height; y++) {
			int i = y * w;
			px[i] = add(px[i], px[i - w]);
			for (int x = 1; x < w; x++) {
				i = y * w + x;
				int mode = (t.data[(y >>> t.blockBits) * wide + (x >>> t.blockBits)] >> 8) & 15;
				int left = px[i - 1], top = px[i - w], topLeft = px[i - w - 1], topRight = px[i - w + 1];
				int guess = switch (mode) {
					case 1 -> left;
					case 2 -> top;
					case 3 -> topRight;
					case 4 -> topLeft;
					case 5 -> average(average(left, topRight), top);
					case 6 -> average(left, topLeft);
					case 7 -> average(left, top);
					case 8 -> average(topLeft, top);
					case 9 -> average(top, topRight);
					case 10 -> average(average(left, topLeft), average(top, topRight));
					case 11 -> select(left, top, topLeft);
					case 12 -> full(left, top, topLeft);
					case 13 -> half(average(left, top), topLeft);
					default -> 0xFF000000;
				};
				px[i] = add(px[i], guess);
			}
		}
		return px;
	}

	/** Adds two colors channel by channel, each wrapping at 256. */
	private static int add(int a, int b) {
		return ((a & 0xFF00FF00) + (b & 0xFF00FF00) & 0xFF00FF00) | ((a & 0x00FF00FF) + (b & 0x00FF00FF) & 0x00FF00FF);
	}

	private static int average(int a, int b) {
		return (((a ^ b) & 0xFEFEFEFE) >>> 1) + (a & b);
	}

	private static int select(int left, int top, int topLeft) {
		int toLeft = 0, toTop = 0;
		for (int s = 0; s < 32; s += 8) {
			int c = (topLeft >>> s) & 0xFF;
			toLeft += Math.abs(((top >>> s) & 0xFF) - c);
			toTop += Math.abs(((left >>> s) & 0xFF) - c);
		}
		return toLeft < toTop ? left : top;
	}

	private static int full(int a, int b, int c) {
		int out = 0;
		for (int s = 0; s < 32; s += 8) out |= Math.clamp(((a >>> s) & 0xFF) + ((b >>> s) & 0xFF) - ((c >>> s) & 0xFF), 0, 255) << s;
		return out;
	}

	private static int half(int a, int b) {
		int out = 0;
		for (int s = 0; s < 32; s += 8) {
			int x = (a >>> s) & 0xFF;
			out |= Math.clamp(x + (x - ((b >>> s) & 0xFF)) / 2, 0, 255) << s;
		}
		return out;
	}
}
