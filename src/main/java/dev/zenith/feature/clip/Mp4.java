package dev.zenith.feature.clip;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * Writes recorded H.264 into an MP4 with the real time of every picture, so a clip runs at the right speed whatever the
 * frame rate did. The picture data is copied as it is.
 */
final class Mp4 {
	private static final int SCALE = 90_000;

	record Result(int frames, long start, double seconds) {
	}

	private static final class Box {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final DataOutputStream out = new DataOutputStream(bytes);

		static Box of(String type, Object... parts) throws IOException {
			Box b = new Box();
			b.out.writeInt(0);
			b.out.write(type.getBytes(StandardCharsets.US_ASCII));
			for (Object p : parts) b.put(p);
			return b;
		}

		void put(Object p) throws IOException {
			switch (p) {
				case Integer i -> out.writeInt(i);
				case Short s -> out.writeShort(s);
				case Byte b -> out.writeByte(b);
				case byte[] a -> out.write(a);
				case Box b -> out.write(b.done());
				default -> throw new IllegalArgumentException();
			}
		}

		byte[] done() {
			byte[] all = bytes.toByteArray();
			ByteBuffer.wrap(all).putInt(0, all.length);
			return all;
		}
	}

	private Mp4() {
	}

	/** A picture's parts without their start codes: offsets and lengths. */
	static List<int[]> units(byte[] d, int length) {
		List<int[]> out = new ArrayList<>();
		int start = -1;
		for (int i = 0; i + 2 < length; ) {
			if (d[i + 2] > 1 || d[i + 2] < 0) i += 3;
			else if (d[i] == 0 && d[i + 1] == 0 && d[i + 2] == 1) {
				if (start >= 0) out.add(new int[]{start, trim(d, start, i)});
				start = i + 3;
				i += 3;
			} else i++;
		}
		if (start >= 0) out.add(new int[]{start, trim(d, start, length)});
		return out;
	}

	private static int trim(byte[] d, int start, int end) {
		while (end > start && d[end - 1] == 0) end--;
		return end - start;
	}

	static Result write(Footage footage, Footage.Cut cut, long to, int width, int height, Path file) throws IOException {
		List<Long> times = new ArrayList<>();
		List<Integer> sizes = new ArrayList<>(), keys = new ArrayList<>();
		byte[] sps = null, pps = null;
		long data = 0;
		byte[] ftyp = Box.of("ftyp", "isom".getBytes(StandardCharsets.US_ASCII), 0x200, "isomiso2avc1mp41".getBytes(StandardCharsets.US_ASCII)).done();
		try (FileChannel channel = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
			 DataOutputStream out = new DataOutputStream(new BufferedOutputStream(java.nio.channels.Channels.newOutputStream(channel), 1 << 18))) {
			out.write(ftyp);
			out.writeInt(1);
			out.writeBytes("mdat");
			out.writeLong(0);
			for (Footage.Piece piece : cut.pieces) {
				long at = 0;
				for (Footage.Shot shot : footage.shots(piece)) {
					if (shot.time() > to) break;
					ByteBuffer direct = org.lwjgl.system.MemoryUtil.memAlloc(shot.size());
					byte[] raw = new byte[shot.size()];
					try {
						piece.read(at, direct);
						direct.flip().get(raw);
					} finally {
						org.lwjgl.system.MemoryUtil.memFree(direct);
					}
					at += shot.size();
					int size = 0;
					for (int[] u : units(raw, raw.length)) {
						int type = raw[u[0]] & 31;
						if (type == 7) sps = Arrays.copyOfRange(raw, u[0], u[0] + u[1]);
						else if (type == 8) pps = Arrays.copyOfRange(raw, u[0], u[0] + u[1]);
						if (type == 7 || type == 8 || type == 9 || type == 12) continue;
						out.writeInt(u[1]);
						out.write(raw, u[0], u[1]);
						size += u[1] + 4;
					}
					if (size == 0) continue;
					data += size;
					times.add(shot.time());
					sizes.add(size);
					if (shot.key()) keys.add(times.size());
				}
			}
			if (times.isEmpty() || sps == null || pps == null || sps.length < 4) throw new IOException("Nothing was recorded for this clip");
			long start = times.getFirst(), end = Math.max(to, times.getLast() + 1_000_000_000L / 60);
			long total = (end - start) * SCALE / 1_000_000_000L;

			Box stts = Box.of("stts", 0, 0), stsz = Box.of("stsz", 0, 0, sizes.size()), stss = Box.of("stss", 0, keys.size());
			int runs = 0, run = 0;
			long last = -1, was = 0;
			for (int i = 0; i < times.size(); i++) {
				long next = ((i + 1 < times.size() ? times.get(i + 1) : end) - start) * SCALE / 1_000_000_000L, length = Math.max(1, next - was);
				was += length;
				if (length != last && run > 0) {
					stts.put(run);
					stts.put((int) last);
					runs++;
					run = 0;
				}
				last = length;
				run++;
				stsz.put(sizes.get(i));
			}
			stts.put(run);
			stts.put((int) last);
			runs++;
			for (int k : keys) stss.put(k);
			byte[] sttsBytes = stts.done();
			ByteBuffer.wrap(sttsBytes).putInt(12, runs);

			byte[] matrix = matrix();
			byte[] avcC = Box.of("avcC", (byte) 1, sps[1], sps[2], sps[3], (byte) 0xFF, (byte) 0xE1, (short) sps.length, sps, (byte) 1, (short) pps.length, pps).done();
			Box colr = Box.of("colr", "nclx".getBytes(StandardCharsets.US_ASCII), (short) 1, (short) 1, (short) 1, (byte) 0);
			byte[] avc1 = Box.of("avc1", new byte[6], (short) 1, new byte[16], (short) width, (short) height, 0x480000, 0x480000, 0, (short) 1, new byte[32], (short) 24, (short) -1, avcC, colr).done();
			Box stbl = Box.of("stbl", Box.of("stsd", 0, 1, avc1), sttsBytes, stss, Box.of("stsc", 0, 1, 1, sizes.size(), 1), stsz,
					Box.of("stco", 0, 1, ftyp.length + 16));
			Box minf = Box.of("minf", Box.of("vmhd", 1, 0, 0), Box.of("dinf", Box.of("dref", 0, 1, Box.of("url ", 1))), stbl);
			Box mdia = Box.of("mdia", Box.of("mdhd", 0, 0, 0, SCALE, (int) total, 0x55C40000),
					Box.of("hdlr", 0, 0, "vide".getBytes(StandardCharsets.US_ASCII), new byte[12], "Zenith\0".getBytes(StandardCharsets.US_ASCII)), minf);
			Box tkhd = Box.of("tkhd", 3, 0, 0, 1, 0, (int) total, 0, 0, 0, 0, matrix, width << 16, height << 16);
			Box mvhd = Box.of("mvhd", 0, 0, 0, SCALE, (int) total, 0x10000, (short) 0x100, new byte[10], matrix, new byte[24], 2);
			out.write(Box.of("moov", mvhd, Box.of("trak", tkhd, mdia)).done());
			out.flush();
			ByteBuffer length = ByteBuffer.allocate(8).putLong(0, data + 16);
			channel.write(length, ftyp.length + 8L);
			return new Result(times.size(), start, (end - start) / 1e9);
		}
	}

	private static byte[] matrix() {
		ByteBuffer b = ByteBuffer.allocate(36);
		b.putInt(0, 0x10000).putInt(16, 0x10000).putInt(32, 0x40000000);
		return b.array();
	}
}
