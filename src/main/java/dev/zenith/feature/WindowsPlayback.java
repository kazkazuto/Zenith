package dev.zenith.feature;

import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.COM.Unknown;
import com.sun.jna.platform.win32.Guid.GUID;
import com.sun.jna.platform.win32.Ole32;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Shared WASAPI loopback on the default render endpoint. Audio stays in the device buffer. */
final class WindowsPlayback {
	private static final GUID ENUMERATOR = new GUID("BCDE0395-E52F-467C-8E3D-C4579291692E");
	private static final GUID DEVICES = new GUID("A95664D2-9614-4F35-A746-DE8DB63617E6");
	private static final GUID AUDIO = new GUID("1CB9AD4C-DBFA-4C32-B178-C2F568A703B2");
	private static final GUID CAPTURE = new GUID("C8ADBD64-E71E-48A0-A4DE-185C395CD317");
	private static final int LOOPBACK = 0x20000, SILENT = 2;

	private WindowsPlayback() {}

	private static void check(int hr) {
		if (hr < 0) throw new IllegalStateException("WASAPI HRESULT " + Integer.toHexString(hr));
	}

	private static final class Endpoint extends Unknown implements AutoCloseable {
		Endpoint(PointerByReference out) { super(out.getValue()); }
		int call(int slot, Object... args) {
			Object[] params = new Object[args.length + 1];
			params[0] = getPointer();
			System.arraycopy(args, 0, params, 1, args.length);
			int hr = _invokeNativeInt(slot, params);
			check(hr);
			return hr;
		}
		Endpoint output(PointerByReference out) {
			call(4, 0, 1, out); // IMMDeviceEnumerator.GetDefaultAudioEndpoint(eRender, eMultimedia)
			return new Endpoint(out);
		}
		Endpoint activate(PointerByReference out) {
			call(3, AUDIO, 1, null, out); // IMMDevice.Activate
			return new Endpoint(out);
		}
		@Override public void close() { Release(); }
	}

	static void listen() throws InterruptedException {
		var ole = Ole32.INSTANCE;
		check(ole.CoInitializeEx(null, 0).intValue());
		try {
			var out = new PointerByReference();
			check(ole.CoCreateInstance(ENUMERATOR, null, 1, DEVICES, out).intValue());
			try (var devices = new Endpoint(out); var speakers = devices.output(out); var client = speakers.activate(out)) {
				client.call(8, out); // IAudioClient.GetMixFormat
				Pointer format = out.getValue();
				Mix mix;
				try {
					mix = new Mix(format);
					client.call(3, 0, LOOPBACK, 1_000_000L, 0L, format, null);
				} finally {
					ole.CoTaskMemFree(format);
				}
				client.call(14, CAPTURE, out); // GetService(IAudioCaptureClient)
				try (var capture = new Endpoint(out)) {
					client.call(10); // Start
					try { mix.poll(capture); }
					finally { client.call(11); } // Stop
				}
			}
		} finally {
			ole.CoUninitialize();
		}
	}

	private static final class Mix {
		private final int channels, rate, stride, bytes;
		private final boolean floating;
		private final DopamineBass.Detector detector;

		Mix(Pointer format) {
			// WAVEFORMATEX, with the subtype at byte 24 for WAVEFORMATEXTENSIBLE.
			int tag = Short.toUnsignedInt(format.getShort(0));
			if (tag == 0xfffe && format.getShort(16) >= 22) tag = format.getInt(24);
			channels = format.getShort(2);
			rate = format.getInt(4);
			stride = format.getShort(12);
			bytes = format.getShort(14) / 8;
			floating = tag == 3;
			if (channels < 1 || rate < 8000 || stride != channels * bytes
					|| !(floating && bytes == 4 || tag == 1 && bytes >= 2 && bytes <= 4))
				throw new IllegalStateException("Unsupported Windows playback format");
			detector = new DopamineBass.Detector(rate, channels);
		}

		void poll(Endpoint capture) throws InterruptedException {
			var buffer = new PointerByReference();
			var count = new IntByReference();
			var flags = new IntByReference();
			long last = System.nanoTime();
			DopamineBass.publish(detector);
			while (!Thread.currentThread().isInterrupted()) {
				capture.call(5, count); // GetNextPacketSize
				if (count.getValue() == 0) {
					long now = System.nanoTime();
					// Some endpoints stop producing packets during silence.
					if (now - last > 30_000_000L) {
						detector.finish(1, (now - last) * 1e-9);
						DopamineBass.publish(detector);
						last = now;
					}
					Thread.sleep(8);
					continue;
				}
				capture.call(3, buffer, count, flags, null, null); // GetBuffer
				int frames = count.getValue();
				if (frames <= 0) continue;
				try {
					boolean silent = (flags.getValue() & SILENT) != 0;
					ByteBuffer data = silent ? null : buffer.getValue().getByteBuffer(0, (long)frames * stride).order(ByteOrder.LITTLE_ENDIAN);
					for (int i = 0; i < frames; i++) {
						for (int ch = 0; ch < channels; ch++) detector.sample(ch, silent ? 0 : sample(data));
					}
				} finally {
					capture.call(4, frames); // ReleaseBuffer
				}
				last = System.nanoTime();
				detector.finish(frames, (double)frames / rate);
				DopamineBass.publish(detector);
			}
		}

		private double sample(ByteBuffer data) {
			if (floating) return data.getFloat();
			if (bytes == 4) return data.getInt() / 2147483648.0;
			if (bytes == 3) return ((data.getShort() & 0xffff) | (data.get() << 16)) / 8388608.0;
			return data.getShort() / 32768.0;
		}
	}
}
