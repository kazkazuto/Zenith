package dev.zenith.feature.clip;

import dev.zenith.Zenith;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * The last stretch of encoded video, on disk or in memory. It is kept in pieces that each start on a full picture, and the
 * oldest piece goes as soon as it is too old or the whole passes its size limit.
 */
final class Footage {
	/** One picture: when it was on screen, how many bytes it took, and whether it stands on its own. */
	record Shot(long time, int size, boolean key) {
	}

	/** Pieces held for a clip being saved. They stay readable until closed, even once they leave the buffer. */
	final class Cut implements AutoCloseable {
		final List<Piece> pieces;

		private Cut(List<Piece> pieces) {
			this.pieces = pieces;
		}

		@Override
		public void close() {
			synchronized (Footage.this) {
				for (Piece p : pieces) {
					p.held--;
					p.free();
				}
			}
		}
	}

	final class Piece {
		final List<Shot> shots = new ArrayList<>();
		long bytes;
		private int held;
		private boolean gone;
		private Path file;
		private FileChannel out;
		private long memory;
		private int room;

		private void add(ByteBuffer data, Shot shot) throws IOException {
			int size = data.remaining();
			if (folder == null) {
				if (bytes + size > room) {
					room = (int) Math.max(bytes + size, Math.max(1 << 18, room * 2L));
					memory = MemoryUtil.nmemReallocChecked(memory, room);
				}
				MemoryUtil.memCopy(MemoryUtil.memAddress(data), memory + bytes, size);
			} else {
				if (out == null) {
					file = folder.resolve(next++ + ".h264");
					out = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
				}
				while (data.hasRemaining()) out.write(data);
			}
			bytes += size;
			shots.add(shot);
		}

		/** Copies out this piece's bytes; safe while more is being added. */
		void read(long from, ByteBuffer into) throws IOException {
			if (file == null) {
				synchronized (Footage.this) {
					MemoryUtil.memCopy(memory + from, MemoryUtil.memAddress(into), into.remaining());
				}
				into.position(into.limit());
				return;
			}
			try (FileChannel in = FileChannel.open(file, StandardOpenOption.READ)) {
				while (into.hasRemaining()) {
					int n = in.read(into, from + into.position());
					if (n < 0) throw new IOException("The recording ended early");
				}
			}
		}

		private void drop() {
			gone = true;
			free();
		}

		private void free() {
			if (!gone || held > 0) return;
			try {
				if (out != null) out.close();
				if (file != null) Files.deleteIfExists(file);
			} catch (IOException e) {
				Zenith.LOG.warn("Couldn't clear a piece of the recording", e);
			}
			out = null;
			if (memory != 0) MemoryUtil.nmemFree(memory);
			memory = 0;
		}
	}

	private final Path folder;
	private final ArrayDeque<Piece> pieces = new ArrayDeque<>();
	private long next, bytes, peak, limit;
	private volatile long keepFrom;

	/** Keeps it in {@code folder}, or in memory when that is null. */
	Footage(Path folder, long limit) throws IOException {
		this.folder = folder;
		this.limit = limit;
		if (folder != null) Files.createDirectories(folder);
	}

	/** Nothing from this moment on is thrown away for being old. */
	void keepFrom(long time) {
		keepFrom = time;
	}

	synchronized void limit(long bytes) {
		limit = bytes;
		trim();
	}

	synchronized void add(ByteBuffer data, long time, boolean key) throws IOException {
		int size = data.remaining();
		if (key) {
			Piece last = pieces.peekLast();
			if (last != null && last.out != null) {
				last.out.close();
				last.out = null;
			}
			pieces.add(new Piece());
		}
		if (pieces.isEmpty()) return;
		pieces.getLast().add(data, new Shot(time, size, key));
		bytes += size;
		trim();
		peak = Math.max(peak, bytes);
	}

	private void trim() {
		while (pieces.size() > 1) {
			var it = pieces.iterator();
			Piece first = it.next(), second = it.next();
			if (bytes <= limit && second.shots.getFirst().time > keepFrom) break;
			pieces.removeFirst();
			bytes -= first.bytes;
			first.drop();
		}
	}

	/** Every whole piece touching this stretch of time, held until closed. */
	synchronized Cut cut(long from, long to) {
		List<Piece> out = new ArrayList<>();
		for (Piece p : pieces) {
			if (p.shots.getFirst().time > to) break;
			// A later piece that still starts in time makes the ones before it unneeded.
			if (p.shots.getFirst().time <= from) {
				out.forEach(o -> o.held--);
				out.clear();
			}
			p.held++;
			out.add(p);
		}
		return new Cut(out);
	}

	synchronized List<Shot> shots(Piece p) {
		return List.copyOf(p.shots);
	}

	synchronized long newest() {
		return pieces.isEmpty() ? 0 : pieces.getLast().shots.getLast().time;
	}

	synchronized long oldest() {
		return pieces.isEmpty() ? 0 : pieces.getFirst().shots.getFirst().time;
	}

	synchronized long bytes() {
		return bytes;
	}

	synchronized long peak() {
		return peak;
	}

	boolean onDisk() {
		return folder != null;
	}

	synchronized void clear() {
		pieces.forEach(Piece::drop);
		pieces.clear();
		bytes = 0;
		if (folder != null) try {
			Files.deleteIfExists(folder);
		} catch (IOException e) {
			// A clip is still being read from it. The next start clears what is left.
		}
	}
}
