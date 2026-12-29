package dev.zenith.feature.clip;

import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.setting.*;
import net.minecraft.client.Minecraft;

/** "Zenith clip that": saves a clip when you say so. Off until the player has read what it does and agreed. */
public final class ClipVoice extends Feature {
	static ClipVoice instance;

	public enum When { ALWAYS, WHILE_HOLDING_KEY }

	final TextSetting phrase = add(new TextSetting("phrase", "Phrase", "What to say. Plain English words work best.", "zenith clip that", 40));
	final IntSetting sensitivity = add(new IntSetting("sensitivity", "Sensitivity", "Higher hears you more easily, lower is fooled less.", 50, 0, 100, "%"));
	private final ChoiceSetting<When> when = add(new ChoiceSetting<>("when", "Listen", "All the time, or only while you hold the listen key.", When.ALWAYS));
	private final BoolSetting tabbed = add(new BoolSetting("tabbed", "Pause when tabbed out", "Lets go of the microphone while another window is in front.", true));

	private Voice voice;
	private boolean was, trying;
	private String heardError = "";

	public ClipVoice() {
		super("clipVoice", "Clip by Voice", "Say \"Zenith clip that\" to save a clip. Everything is recognized on this computer.", Category.UTILITY, false);
		instance = this;
		add(new ActionSetting("try", "Microphone and Try it", "Pick your microphone, see its level and check that it hears you.", "Open", ClipVoiceScreen::open));
	}

	@Override
	public void init() {
		was = enabled();
	}

	static boolean allowed() {
		return Voice.supported() && Config.get().clipVoiceAgreed && Voice.installed();
	}

	/** Whether the microphone is open for this right now. */
	public static boolean listening() {
		return instance != null && instance.voice != null && Microphone.open();
	}

	/** The Try it page is open: it listens there without saving anything. */
	public static void trying(boolean on) {
		instance.trying = on;
	}

	private static java.util.function.Consumer<Voice.Heard> page;

	static void page(java.util.function.Consumer<Voice.Heard> to) {
		page = to;
	}

	void tick(Minecraft mc, boolean recording) {
		if (enabled() && !was && !allowed()) {
			// Reading what it does comes first.
			setEnabled(false);
			ClipVoiceScreen.open();
		}
		was = enabled();
		boolean key = Zenith.LISTEN_KEY.isDown();
		boolean listen = allowed() && (trying || enabled() && recording && (mc.isWindowActive() || !tabbed.on()) && (when.get() == When.ALWAYS || key));
		if (voice != null && (!allowed() || !trying && (!enabled() || !recording) || !voice.phrase().equals(Voice.tidy(phrase.get())) && !(mc.screen instanceof dev.zenith.ui.ZenithScreen))) {
			voice.close();
			voice = null;
		}
		if (listen && voice == null) voice = new Voice(phrase.get(), sensitivity.get(), heard -> mc.execute(() -> heard(heard)));
		if (voice == null) return;
		voice.sensitivity(sensitivity.get());
		if (listen && voice.error().isEmpty()) Microphone.listen(voice);
		else Microphone.stop(voice);
		String wrong = voice.error();
		if (!wrong.equals(heardError)) {
			heardError = wrong;
			if (!wrong.isEmpty() && !trying) ClipThat.say(wrong, false);
		}
	}

	private void heard(Voice.Heard h) {
		if (trying) {
			if (page != null) page.accept(h);
			return;
		}
		if (h.match() && enabled()) ClipThat.voice();
	}

	static String error() {
		return instance.voice == null ? "" : !instance.voice.error().isEmpty() ? instance.voice.error() : Microphone.error();
	}

	static boolean ready() {
		return instance.voice != null && instance.voice.ready();
	}

	static Voice engine() {
		return instance.voice;
	}

	void stop() {
		if (voice != null) voice.close();
		voice = null;
	}
}
