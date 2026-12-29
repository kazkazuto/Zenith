package dev.zenith.feature.clip;

import com.sun.jna.*;
import com.sun.jna.platform.win32.COM.Unknown;
import com.sun.jna.platform.win32.Guid.GUID;
import com.sun.jna.platform.win32.Ole32;
import com.sun.jna.platform.win32.WinNT;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;
import com.sun.jna.win32.StdCallLibrary;
import dev.zenith.Zenith;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * What the game plays, taken from Windows after the game has mixed it. Windows 11 can hand over one program's sound
 * alone; older versions only have everything the computer plays.
 */
final class GameSound {
	/** The game\'s sound library plays a sound this long after it is asked to, which would leave clips with sound behind picture. */
	static final long LATE = 72_000_000L;

	/** The first Windows build with one-program loopback, by Microsoft's own list. */
	private static final int ALONE_FROM = 20348;
	private static final int LOOPBACK = 0x20000, CONVERT = 0x80000000, QUALITY = 0x08000000, SILENT = 2;
	private static final GUID ENUMERATOR = new GUID("BCDE0395-E52F-467C-8E3D-C4579291692E");
	private static final GUID DEVICES = new GUID("A95664D2-9614-4F35-A746-DE8DB63617E6");
	private static final GUID AUDIO = new GUID("1CB9AD4C-DBFA-4C32-B178-C2F568A703B2");
	private static final GUID CAPTURE = new GUID("C8ADBD64-E71E-48A0-A4DE-185C395CD317");
	private static final GUID UNKNOWN = new GUID("00000000-0000-0000-C000-000000000046");
	private static final GUID AGILE = new GUID("94EA2B94-E9CC-49E0-C0FF-EE64CA8F5B90");
	private static final GUID HANDLER = new GUID("41D949AB-9862-444A-80F6-C261334DA5EB");

	private final Track track;
	private final boolean alone;
	private volatile Thread thread;
	private volatile String error = "";

	GameSound(Track track, boolean alone) {
		this.track = track;
		this.alone = alone;
		thread = Thread.ofPlatform().daemon().name("Zenith clip sound").start(this::run);
	}

	static boolean supported() {
		return Ffmpeg.WINDOWS;
	}

	/** Whether Windows can hand over the game's sound without everything else that is playing. */
	static boolean canBeAlone() {
		return Ffmpeg.WINDOWS && build() >= ALONE_FROM;
	}

	private static int build = -1;

	private static int build() {
		if (build < 0) try {
			var v = new WinNT.OSVERSIONINFOEX();
			Function.getFunction("ntdll", "RtlGetVersion").invokeInt(new Object[]{v});
			v.read();
			build = v.dwBuildNumber.intValue();
		} catch (Throwable e) {
			build = 0;
		}
		return build;
	}

	String error() {
		return error;
	}

	void close() {
		Thread t = thread;
		thread = null;
		if (t != null) t.interrupt();
	}

	private void run() {
		int tries = 0;
		while (thread == Thread.currentThread()) {
			try {
				listen();
			} catch (InterruptedException e) {
				return;
			} catch (Throwable e) {
				// Unplugging a headset ends the stream; the next try finds the new device.
				if (tries++ == 0) Zenith.LOG.info("Clip sound stopped, trying again", e);
				error = "Game sound isn't available right now";
				try {
					Thread.sleep(Math.min(30_000, 1000L << Math.min(5, tries)));
				} catch (InterruptedException x) {
					return;
				}
			}
		}
	}

	private static void check(int hr) {
		if (hr < 0) throw new IllegalStateException("WASAPI HRESULT " + Integer.toHexString(hr));
	}

	private static final class Com extends Unknown implements AutoCloseable {
		Com(PointerByReference out) {
			super(out.getValue());
		}

		void call(int slot, Object... args) {
			Object[] all = new Object[args.length + 1];
			all[0] = getPointer();
			System.arraycopy(args, 0, all, 1, args.length);
			check(_invokeNativeInt(slot, all));
		}

		@Override
		public void close() {
			Release();
		}
	}

	private void listen() throws InterruptedException {
		var ole = Ole32.INSTANCE;
		check(ole.CoInitializeEx(null, Ole32.COINIT_MULTITHREADED).intValue());
		try (Com client = alone ? mine() : everything()) {
			// Asked for as plain 48 kHz stereo; Windows converts.
			Memory format = new Memory(18);
			format.setShort(0, (short) 1);
			format.setShort(2, (short) 2);
			format.setInt(4, Track.RATE);
			format.setInt(8, Track.RATE * 4);
			format.setShort(12, (short) 4);
			format.setShort(14, (short) 16);
			format.setShort(16, (short) 0);
			client.call(3, 0, LOOPBACK | CONVERT | QUALITY, 2_000_000L, 0L, format, null);
			var out = new PointerByReference();
			client.call(14, CAPTURE, out);
			try (Com capture = new Com(out)) {
				client.call(10);
				error = "";
				try {
					poll(capture);
				} finally {
					client.call(11);
				}
			}
		} finally {
			ole.CoUninitialize();
		}
	}

	private void poll(Com capture) throws InterruptedException {
		var buffer = new PointerByReference();
		var count = new IntByReference();
		var flags = new IntByReference();
		short[] data = new short[Track.RATE / 5 * 2];
		while (thread == Thread.currentThread()) {
			capture.call(5, count);
			if (count.getValue() == 0) {
				Thread.sleep(8);
				continue;
			}
			capture.call(3, buffer, count, flags, null, null);
			int n = count.getValue();
			long now = System.nanoTime();
			try {
				if (n > 0) {
					if (data.length < n * 2) data = new short[n * 2];
					if ((flags.getValue() & SILENT) != 0) java.util.Arrays.fill(data, 0, n * 2, (short) 0);
					else buffer.getValue().read(0, data, 0, n * 2);
				}
			} finally {
				capture.call(4, n);
			}
			track.add(data, n, now);
		}
	}

	private static Com everything() {
		var out = new PointerByReference();
		check(Ole32.INSTANCE.CoCreateInstance(ENUMERATOR, null, 1, DEVICES, out).intValue());
		try (Com devices = new Com(out)) {
			devices.call(4, 0, 0, out);
			try (Com speakers = new Com(out)) {
				speakers.call(3, AUDIO, 1, null, out);
				return new Com(out);
			}
		}
	}

	// ---- one program's sound: Windows answers through an object of ours ----

	private interface Mmdevapi extends StdCallLibrary {
		Mmdevapi INSTANCE = Native.load("Mmdevapi", Mmdevapi.class);

		int ActivateAudioInterfaceAsync(WString path, GUID id, Pointer params, Pointer handler, PointerByReference operation);
	}

	private interface Query extends StdCallLibrary.StdCallCallback {
		int call(Pointer self, Pointer id, Pointer out);
	}

	private interface Count extends StdCallLibrary.StdCallCallback {
		int call(Pointer self);
	}

	private interface Done extends StdCallLibrary.StdCallCallback {
		int call(Pointer self, Pointer operation);
	}

	/** Kept for good: Windows may still let go of it after the answer has come. */
	private static final class Handler {
		volatile CountDownLatch answered = new CountDownLatch(1);
		final Query query = (self, id, out) -> {
			byte[] asked = id.getByteArray(0, 16);
			for (GUID g : new GUID[]{UNKNOWN, AGILE, HANDLER}) {
				if (!java.util.Arrays.equals(asked, bytes(g))) continue;
				out.setPointer(0, self);
				return 0;
			}
			out.setPointer(0, null);
			return 0x80004002;
		};
		final Count add = self -> 2, release = self -> 1;
		final Done done = (self, operation) -> {
			answered.countDown();
			return 0;
		};
		final Memory table = new Memory(Native.POINTER_SIZE * 4L), object = new Memory(Native.POINTER_SIZE);

		Handler() {
			Callback[] all = {query, add, release, done};
			for (int i = 0; i < 4; i++) table.setPointer((long) i * Native.POINTER_SIZE, CallbackReference.getFunctionPointer(all[i]));
			object.setPointer(0, table);
		}

		private static byte[] bytes(GUID g) {
			g.write();
			return g.getPointer().getByteArray(0, 16);
		}
	}

	private static Handler handler;

	private static synchronized Com mine() throws InterruptedException {
		if (handler == null) handler = new Handler();
		handler.answered = new CountDownLatch(1);
		Memory who = new Memory(12);
		who.setInt(0, 1); // one process and what it starts
		who.setInt(4, (int) ProcessHandle.current().pid());
		who.setInt(8, 0);
		Memory params = new Memory(24);
		params.clear();
		params.setShort(0, (short) 65); // VT_BLOB
		params.setInt(8, 12);
		params.setPointer(16, who);
		var out = new PointerByReference();
		check(Mmdevapi.INSTANCE.ActivateAudioInterfaceAsync(new WString("VAD\\Process_Loopback"), AUDIO, params, handler.object, out));
		try (Com operation = new Com(out)) {
			if (!handler.answered.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Windows didn't answer");
			var result = new IntByReference();
			var client = new PointerByReference();
			operation.call(3, result, client);
			check(result.getValue());
			java.lang.ref.Reference.reachabilityFence(who);
			return new Com(client);
		}
	}
}
