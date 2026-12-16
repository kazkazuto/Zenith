package dev.zenith.cape;

/** The pictures of one cape: every frame of it, for both shapes. Frames are ABGR pixels, 200 wide. */
interface CapeSource {
	int WIDTH = 200;
	int CLASSIC_H = 320, LONG_H = 480;

	/** How many frames, and how long each shows (ms). */
	int frames();

	int durationMs(int frame);

	/** One frame as ABGR pixels: {@code WIDTH} by {@code height(shape)}. */
	int[] frame(boolean longShape, int frame);

	/** The whole picture (not cut to the cape) as {@code thumbSize()} ABGR pixels, or null if the file has none. */
	default int[] thumb(int frame) {
		return null;
	}

	/** Width and height of {@link #thumb}, or null. */
	default int[] thumbSize() {
		return null;
	}

	/** This cape's own picture size; HD capes are bigger than the usual 200 wide. */
	default int width() {
		return WIDTH;
	}

	default int heightOf(boolean longShape) {
		return height(longShape);
	}

	static int height(boolean longShape) {
		return longShape ? LONG_H : CLASSIC_H;
	}

	default int totalMs() {
		int t = 0;
		for (int i = 0; i < frames(); i++) t += durationMs(i);
		return Math.max(1, t);
	}

	/** The frame showing {@code ms} milliseconds into the loop. */
	default int frameAt(long ms) {
		if (frames() <= 1) return 0;
		long t = ms % totalMs();
		for (int i = 0; i < frames(); i++) {
			t -= durationMs(i);
			if (t < 0) return i;
		}
		return frames() - 1;
	}
}
