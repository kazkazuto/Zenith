package dev.zenith.feature;

import com.sun.jna.*;

import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.Files;

/** Puts a picture on the Windows clipboard without Java's desktop classes, for when those won't. Not for the game thread. */
final class WindowsClipboard {
	private static final int CF_DIB = 8, MOVEABLE = 2, HEADER = 40;
	static volatile String problem = "";

	private WindowsClipboard() {
	}

	static boolean write(File file) {
		try {
			byte[] png = Files.readAllBytes(file.toPath());
			BufferedImage image = javax.imageio.ImageIO.read(new ByteArrayInputStream(png));
			if (image == null) return fail("not a picture");
			byte[] dib = dib(image);
			if (user("OpenClipboard").invokeInt(new Object[]{Pointer.NULL}) == 0) return fail("held by another program (" + Native.getLastError() + ")");
			try {
				user("EmptyClipboard").invokeInt(new Object[0]);
				// The plain picture for every program, and the PNG for those that take it as it is.
				boolean put = put(CF_DIB, dib);
				if (put) put(user("RegisterClipboardFormatW").invokeInt(new Object[]{new WString("PNG")}), png);
				return put || fail("refused (" + Native.getLastError() + ")");
			} finally {
				user("CloseClipboard").invokeInt(new Object[0]);
			}
		} catch (Exception | LinkageError e) {
			return fail(e.toString());
		}
	}

	private static boolean fail(String why) {
		problem = why;
		return false;
	}

	/** Windows owns the memory once it has taken it. */
	private static boolean put(int format, byte[] data) {
		Pointer at = kernel("GlobalAlloc").invokePointer(new Object[]{MOVEABLE, (long) data.length});
		if (at == null) return false;
		Pointer open = kernel("GlobalLock").invokePointer(new Object[]{at});
		if (open != null) {
			open.write(0, data, 0, data.length);
			kernel("GlobalUnlock").invokeInt(new Object[]{at});
			if (user("SetClipboardData").invokePointer(new Object[]{format, at}) != null) return true;
		}
		kernel("GlobalFree").invokePointer(new Object[]{at});
		return false;
	}

	/** A bitmap as Windows keeps it: a header, then blue, green, red and a spare byte per pixel, from the bottom row up. */
	static byte[] dib(BufferedImage image) {
		int w = image.getWidth(), h = image.getHeight();
		var out = java.nio.ByteBuffer.allocate(HEADER + w * h * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN);
		out.putInt(HEADER).putInt(w).putInt(h).putShort((short) 1).putShort((short) 32).putInt(0).putInt(w * h * 4).putInt(0).putInt(0).putInt(0).putInt(0);
		int[] row = new int[w];
		for (int y = h - 1; y >= 0; y--) {
			image.getRGB(0, y, w, 1, row, 0, w);
			for (int c : row) out.putInt(c & 0xFFFFFF);
		}
		return out.array();
	}

	private static Function user(String name) {
		return Function.getFunction("user32", name, Function.ALT_CONVENTION);
	}

	private static Function kernel(String name) {
		return Function.getFunction("kernel32", name, Function.ALT_CONVENTION);
	}
}
