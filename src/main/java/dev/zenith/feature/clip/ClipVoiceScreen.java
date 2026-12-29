package dev.zenith.feature.clip;

import dev.zenith.Config;
import dev.zenith.ui.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

import java.util.*;

/** What listening means, said before it is turned on, and a place to try it without saving anything. */
public final class ClipVoiceScreen extends ClipPage {
	private final List<Voice.Heard> heard = new ArrayList<>();
	private List<String> devices = List.of();

	private ClipVoiceScreen(Screen back) {
		super("Clip by voice", back, 440);
	}

	public static void open() {
		var mc = Minecraft.getInstance();
		if (!(mc.screen instanceof ClipVoiceScreen)) mc.setScreen(new ClipVoiceScreen(mc.screen));
	}

	@Override
	protected void init() {
		Thread.ofVirtual().start(() -> {
			var found = Microphone.devices();
			minecraft.execute(() -> devices = found);
		});
		ClipVoice.page(h -> {
			heard.addFirst(h);
			while (heard.size() > 8) heard.removeLast();
		});
	}

	@Override
	public void removed() {
		ClipVoice.trying(false);
		ClipVoice.page(null);
		super.removed();
	}

	@Override
	void draw(GuiGraphicsExtractor g, int x, int y, int w, int bottom) {
		boolean allowed = ClipVoice.allowed(), on = ClipVoice.instance.enabled();
		int right = x + w, tx = x + button(g, x, y, "Done", false, null, this::onClose);
		Draw.text(g, font, "Clip by voice", tx + 3, y + 4, Theme.TEXT);
		if (allowed) {
			String label = on ? "Turn off" : "Turn on";
			int bw = font.width(label) + 12;
			button(g, right - bw, y, bw, label, !on, null, () -> {
				ClipVoice.instance.setEnabled(!on);
				Config.save();
			});
		}
		y += 30;
		if (!Voice.supported()) {
			words(g, "Clip by voice is only available on Windows for now.", x, y, w, Theme.TEXT);
			return;
		}
		if (!allowed) {
			y = words(g, "Say \"Zenith clip that\" and the last moments are saved, whether or not anything dropped.", x, y, w, Theme.TEXT) + 6;
			for (String line : List.of("Your microphone is open while clips are recording.", "What you say is recognized on this computer and forgotten right away. It is never saved or sent.",
					"A \"Microphone on\" sign shows whenever it is listening.", "Turning it off lets go of the microphone at once.")) {
				Draw.circle(g, x + 3, y + 4, 2, FriendsScreen.accent(x, y));
				y = words(g, line, x + 11, y, w - 11, Theme.TEXT) + 2;
			}
			y += 5;
			if (Voice.FETCH.running()) {
				Draw.round(g, x, y, w - 40, 8, 4, 0x66000000);
				Draw.round(g, x, y, Math.max(8, Math.round((w - 40) * Voice.FETCH.progress())), 8, 4, FriendsScreen.accent(x, y));
				Draw.textRight(g, font, Math.round(Voice.FETCH.progress() * 100) + "%", right, y, Theme.MUTED);
				button(g, x, y + 14, "Stop", false, null, Voice.FETCH::cancel);
				return;
			}
			if (!Voice.installed()) y = words(g, "It needs two free downloads under the Apache 2.0 license: the Vosk engine from repo1.maven.org and its English voice files from alphacephei.com. They take about 125 MB on the drive.", x, y, w, Theme.MUTED) + 5;
			if (!Voice.FETCH.error().isEmpty()) y = words(g, Voice.FETCH.error(), x, y, w, Theme.BAD) + 3;
			button(g, x, y, Voice.installed() ? "I agree, turn it on" : "I agree, download 67 MB", true, null, () -> {
				Runnable done = () -> {
					Config.get().clipVoiceAgreed = true;
					Config.save();
				};
				if (Voice.installed()) {
					done.run();
					ClipVoice.instance.setEnabled(true);
				} else Voice.download(() -> minecraft.execute(done));
			});
			return;
		}
		ClipVoice.trying(true);
		y = section(g, "Microphone", x, y, w);
		String picked = Config.get().clipMic;
		int nw = w - 44;
		button(g, x, y, 18, "<", false, null, () -> pick(-1));
		Draw.textCentered(g, font, Draw.fit(font, picked.isEmpty() ? "The one Windows uses" : picked.replaceFirst("^OpenAL Soft on ", ""), nw - 6), x + w / 2, y + 4, Theme.TEXT);
		button(g, right - 18, y, 18, ">", false, null, () -> pick(1));
		y += 22;
		Draw.round(g, x, y, w, 8, 4, 0x66000000);
		float level = (float) Math.sqrt(Microphone.level());
		if (level > .02f) Draw.round(g, x, y, Math.max(8, Math.round(w * Math.min(1, level))), 8, 4, level > .95f ? Theme.BAD : Theme.GOOD);
		y += 14;
		String wrong = ClipVoice.error();
		y = section(g, "Try it", x, y, w);
		y = words(g, !wrong.isEmpty() ? wrong : ClipVoice.ready() ? "Say \"" + Voice.tidy(ClipVoice.instance.phrase.get()) + "\". Nothing is saved from here." : "Getting ready", x, y, w, wrong.isEmpty() ? Theme.TEXT : Theme.BAD) + 5;
		for (Voice.Heard h : heard) {
			if (y + 15 > bottom) break;
			Draw.round(g, x, y, w, 14, 4, 0x4907101C);
			Draw.circle(g, x + 8, y + 7, 3, h.match() ? Theme.GOOD : Theme.FAINT);
			String end = h.match() ? "Would clip, " + Math.round(h.sure() * 100) + "% sure" : h.sure() > 0 ? "Not sure enough, " + Math.round(h.sure() * 100) + "%" : "No match";
			Draw.text(g, font, Draw.fit(font, h.text(), w - 30 - font.width(end)), x + 16, y + 3, Theme.TEXT);
			Draw.textRight(g, font, end, right - 5, y + 3, h.match() ? Theme.GOOD : Theme.MUTED);
			y += 16;
		}
	}

	private void pick(int by) {
		List<String> all = new ArrayList<>(List.of(""));
		all.addAll(devices);
		int at = Math.max(0, all.indexOf(Config.get().clipMic));
		String next = all.get(Math.floorMod(at + by, all.size()));
		Config.get().clipMic = next;
		Config.save();
		Microphone.use(next);
	}

	void show(Voice.Heard h) {
		heard.addFirst(h);
	}
}
