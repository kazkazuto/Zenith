package dev.zenith.feature.clip;

import dev.zenith.core.Owner;
import dev.zenith.feature.scene.Gamble;
import dev.zenith.testmode.TestMode;
import dev.zenith.ui.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

import java.util.*;

/** The owner's test bench: pretend triggers and pretend trouble, through the same path a real clip takes, with a report. */
public final class ClipTestScreen extends ClipPage {
	private static final List<String> LOG = new ArrayList<>();
	private static ClipThat.Report seen;
	private static Fps fps;

	private ClipTestScreen(Screen back) {
		super("Clip test", back, 520);
	}

	public static void open() {
		if (!Owner.is()) return;
		var mc = Minecraft.getInstance();
		mc.setScreen(new ClipTestScreen(mc.screen instanceof ClipTestScreen ? null : mc.screen));
	}

	private static void log(String line) {
		LOG.addFirst(line);
		while (LOG.size() > 60) LOG.removeLast();
	}

	/** Every action goes through here, so nobody else can reach one. */
	private void act(String what, Runnable run) {
		if (!Owner.is()) return;
		log("§7> " + what);
		run.run();
	}

	private static ClipThat.Trigger fake(String kind, String item, String tier, String source, double value, long since, long at) {
		return new ClipThat.Trigger(kind, item, tier, source, value, since, at, false, true);
	}

	private void fire(ClipThat.Trigger... all) {
		if (ClipThat.recorder() == null) {
			log("§cNot recording: " + ClipThat.state());
			return;
		}
		for (var t : all) ClipThat.instance.trigger(t);
	}

	/** Runs a real Drop Gamble preview and clips when it has shown its prize, the way a real drop does. */
	private void gamble() {
		long at = System.currentTimeMillis();
		minecraft.setScreen(null);
		TestMode.command("gamble-warden");
		Thread.ofVirtual().start(() -> {
			try {
				boolean began = false;
				for (int i = 0; i < 400; i++) {
					Thread.sleep(100);
					boolean hidden = minecraft.submit(Gamble::hidesHistory).join();
					began |= hidden;
					if (began && !hidden || !began && i > 60) break;
				}
				boolean ran = began;
				minecraft.execute(() -> {
					log(ran ? "Drop Gamble took " + (System.currentTimeMillis() - at) / 1000 + " s before the clip was asked for" : "§cDrop Gamble didn't start");
					if (ran) fire(fake("Drop", "Warden Heart", "RNGESUS", "Warden", 240e6, 88, at));
				});
			} catch (InterruptedException ignored) {
			}
		});
	}

	@Override
	void draw(GuiGraphicsExtractor g, int x, int y, int w, int bottom) {
		if (!Owner.is()) {
			onClose();
			return;
		}
		int right = x + w, tx = x + button(g, x, y, "Done", false, null, this::onClose);
		Draw.text(g, font, "Clip test", tx + 3, y + 4, Theme.TEXT);
		int cw = font.width("Delete all test clips") + 12;
		button(g, right - cw, y, cw, "Delete all test clips", false, "Only clips marked TEST", () -> act("Delete test clips", () -> ClipThat.work(() -> {
			int n = 0;
			for (var c : ClipStore.all()) if (c.about().test) {
				ClipStore.delete(c);
				n++;
			}
			int gone = n;
			minecraft.execute(() -> log("Deleted " + gone));
			return null;
		}, wrong -> {
			if (wrong != null) log("§c" + wrong);
		})));
		y += 30;
		long now = System.currentTimeMillis();
		record Do(String label, Runnable press) {
		}
		String seraph = "Riftborn Seraph";
		List<Do> all = List.of(
				new Do("Core drop", () -> fire(fake("Drop", "Judgement Core", "RNGESUS", seraph, 900e6, 412, now))),
				new Do("Epic drop", () -> fire(fake("Drop", "Null Ovoid", "EPIC", seraph, 6e6, 12, now))),
				new Do("Two at once", () -> fire(fake("Drop", "Judgement Core", "RNGESUS", seraph, 900e6, 412, now), fake("Drop", "Null Atom", "RARE", seraph, 2e6, -1, now))),
				new Do("First find", () -> fire(fake("First find", "Golden Droplet", "LEGENDARY", "Golden Dragon", 515e6, -1, now))),
				new Do("Close miss", () -> fire(fake("Close miss", "Judgement Core", "", seraph, 0, -1, now))),
				new Do("Boss best", () -> fire(fake("Personal best", seraph + " in 14.3s", "", seraph, 0, -1, now))),
				new Do("Drop Gamble", this::gamble),
				new Do("Phrase heard", () -> fire(fake("Voice", "", "", "", 0, -1, now))),
				new Do(ClipStore.pretendFull ? "Drive full: ON" : "Drive full", () -> ClipStore.pretendFull = !ClipStore.pretendFull),
				new Do("Crash encoder", () -> {
					if (ClipThat.recorder() != null) ClipThat.recorder().crash();
				}),
				new Do(Ffmpeg.pretendMissing ? "No encoder: ON" : "No encoder", () -> {
					Ffmpeg.pretendMissing = !Ffmpeg.pretendMissing;
					ClipThat.instance.again();
				}),
				new Do(Microphone.pretendNone ? "No microphone: ON" : "No microphone", () -> Microphone.pretendNone = !Microphone.pretendNone),
				new Do("Measure FPS", () -> {
					if (fps == null) {
						fps = new Fps();
						minecraft.setScreen(null);
						ClipThat.say("Stand still for 26 seconds", true);
					}
				}));
		int bx = x;
		for (Do d : all) {
			int bw = font.width(d.label) + 12;
			if (bx + bw > right) {
				bx = x;
				y += 19;
			}
			bx += button(g, bx, y, d.label, d.label.endsWith("ON"), null, () -> act(d.label, d.press));
		}
		y += 22;
		for (String line : ClipThat.now()) y = words(g, line, x, y, w, Theme.MUTED);
		Recorder r = ClipThat.recorder();
		if (r != null) y = words(g, "Frames: " + r.taken.get() + " copied, " + r.filed.get() + " encoded, " + r.dropped.get() + " dropped. Most held: " + ClipThat.bytes(ClipThat.footage().peak()), x, y, w, Theme.MUTED);
		y = section(g, "Results", x, y + 2, w);
		g.enableScissor(px, y, px + pw, bottom);
		for (String line : LOG) {
			if (y >= bottom) break;
			y = words(g, line, x, y, w, Theme.TEXT);
		}
		g.disableScissor();
	}

	/** Called every tick: picks up finished reports and runs the FPS measurement. */
	static void watch() {
		var report = ClipThat.report();
		if (report != seen) {
			seen = report;
			if (report != null && Owner.is()) log(!report.problem().isEmpty() ? "§c" + report.title() + ": " + report.problem()
					: "§a" + report.title() + "§r: " + report.frames() + " frames, " + report.dropped() + " dropped since it started, " + report.encoder() + ", sound " + (report.game() ? "found" : "silent") + (report.mic() ? " with microphone" : "")
					+ String.format(Locale.US, ", sound ends %.0f ms before the picture, %.1f s, ", -report.soundOff() * 1000, report.seconds()) + ClipThat.bytes(report.size()) + ", saved in " + report.took() + " ms");
		}
		if (fps != null && fps.step()) fps = null;
	}

	/** Frames a second with recording on and off, taking turns so a changing scene is fair to both. */
	private static final class Fps {
		private final long[] frames = new long[2], time = new long[2];
		private long began = System.nanoTime(), last, lastFrames;
		private final long spent = FrameTap.spentNanos;
		private int turn = -1;

		boolean step() {
			long now = System.nanoTime(), all = FrameTap.shown;
			int at = (int) ((now - began) / 1_000_000_000L);
			if (at < 2) return false;
			// Five seconds each way. The first two of each are left out, since recording takes a moment to start.
			int which = (at - 2) / 5;
			if (which >= 8) {
				ClipThat.rest = false;
				double on = frames[0] * 1e9 / Math.max(1, time[0]), off = frames[1] * 1e9 / Math.max(1, time[1]);
				log(String.format(Locale.US, "§eFPS: %.0f recording, %.0f not, a cost of %.1f%%. Game thread: %.2f ms a copied frame", on, off, (off - on) / off * 100,
						(FrameTap.spentNanos - spent) / 1e6 / Math.max(1, time[0] * 60 / 1_000_000_000L)));
				open();
				return true;
			}
			if (which != turn) {
				turn = which;
				ClipThat.rest = (which + which / 2) % 2 == 1;
				last = 0;
			}
			if ((now - began) / 1_000_000 - 2000 - which * 5000L < 2000) return false;
			if (last != 0) {
				frames[(which + which / 2) % 2] += all - lastFrames;
				time[(which + which / 2) % 2] += now - last;
			}
			last = now;
			lastFrames = all;
			return false;
		}
	}
}
