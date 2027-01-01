package dev.zenith.feature;

import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Feature;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.IntSetting;
import dev.zenith.ui.Toasts;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Says when your material stash is nearly full and when it is full, since whatever doesn't fit is lost. */
public final class StashAlert extends Feature {
	enum Alert {NONE, NEARLY, FULL, LOST}

	private static final Pattern HOLDS = Pattern.compile("^You have ([\\d,]{1,12})/([\\d,]{1,12}) materials stashed away!!.*$");
	private static final Pattern LOST = Pattern.compile("^YOUR STASH IS FULL! It holds [\\d,]+ materials; ([\\d,]+ .+?) (?:was|were) lost\\..*$");
	private static final Pattern TAKEN = Pattern.compile("^You picked up ([\\d,]{1,12}) materials? from your stash!.*$");
	private static final Pattern EMPTY = Pattern.compile("^(?:Your stash is now empty!|You have nothing stashed away!).*$");

	private final IntSetting early = add(new IntSetting("early", "Warn at", "How full it is when you get the first warning. 100% only tells you once it's full.", 85, 50, 100, "%"));
	private final IntSetting again = add(new IntSetting("again", "Remind every", "While it's full, how often it tells you again until there's room. 0 only tells you once.", 15, 0, 120, "s"));
	private final BoolSetting title = add(new BoolSetting("title", "Big text", "Shows it across the screen, along with the pop-up.", true));
	private final BoolSetting sound = add(new BoolSetting("sound", "Sound", "Plays a sound with it.", true)).preview(() -> chime(true));

	private Alert told = Alert.NONE;
	private long held, room, saidAt;
	private boolean losing;
	/** What the alert is about: "65,948 of 70,000", or what was lost. */
	private String detail = "";

	public StashAlert() {
		super("stashAlert", "Full Stash Alert", "Warns you when your material stash is nearly full, and keeps reminding you while it's full, as anything more you pick up is lost until you make room. From Eclipse by StylerWKeys.", Category.INVENTORY, true);
	}

	@Override
	public void init() {
		Chat.listen(l -> {
			Alert alert = line(l.text().strip(), System.currentTimeMillis());
			if (enabled() && alert != Alert.NONE) show(alert);
		});
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			// With a menu open you'd miss it, or you're already emptying the stash.
			if (!enabled() || mc.player == null || mc.screen != null) return;
			Alert alert = due(System.currentTimeMillis());
			if (alert != Alert.NONE) show(alert);
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> told = Alert.NONE);
	}

	/** The reminder, when it's time for another: only while it's still full. */
	Alert due(long now) {
		if (told != Alert.FULL || again.get() == 0 || now - saidAt < again.get() * 1000L) return Alert.NONE;
		saidAt = now;
		return losing ? Alert.LOST : Alert.FULL;
	}

	/** What this line should alert about: each step up once, and the first thing lost. */
	Alert line(String line, long now) {
		Matcher m = LOST.matcher(line);
		if (m.matches()) {
			boolean first = told != Alert.FULL || !losing;
			told = Alert.FULL;
			losing = true;
			detail = m.group(1);
			if (!first) return Alert.NONE;
			saidAt = now;
			return Alert.LOST;
		}
		if (EMPTY.matcher(line).matches()) {
			told = Alert.NONE;
			losing = false;
			held = 0;
			return Alert.NONE;
		}
		if ((m = TAKEN.matcher(line)).matches()) {
			// It can hold more than its limit, so taking some out doesn't always make room.
			held = Math.max(0, Math.max(held, told == Alert.FULL ? room : 0) - number(m.group(1)));
			if (told == Alert.FULL && held < room || room == 0) {
				told = held * 100 >= room * early.get() && room > 0 ? Alert.NEARLY : Alert.NONE;
				losing = false;
			}
			return Alert.NONE;
		}
		if (!(m = HOLDS.matcher(line)).matches()) return Alert.NONE;
		held = number(m.group(1));
		room = number(m.group(2));
		if (room <= 0) return Alert.NONE;
		Alert is = held >= room ? Alert.FULL : held * 100 >= room * early.get() ? Alert.NEARLY : Alert.NONE;
		boolean more = is.ordinal() > told.ordinal();
		told = is;
		if (is != Alert.FULL) losing = false;
		if (!losing) detail = m.group(1) + " of " + m.group(2);
		if (!more) return Alert.NONE;
		saidAt = now;
		return is;
	}

	private static long number(String digits) {
		return Long.parseLong(digits.replace(",", ""));
	}

	String detail() {
		return detail;
	}

	void show(Alert alert) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		boolean nearly = alert == Alert.NEARLY;
		if (title.on()) {
			mc.gui.setTimes(0, 50, 10);
			mc.gui.setSubtitle(Component.literal(nearly ? "§7" + detail : alert == Alert.LOST ? "§f" + detail + " §7lost. §f/pickupstash" : "§7Make room, then §f/pickupstash"));
			mc.gui.setTitle(Component.literal(nearly ? "§6§lSTASH NEARLY FULL" : "§c§lSTASH FULL"));
		}
		Toasts.show(nearly ? "§6Your stash is nearly full" : alert == Alert.LOST ? "§cStash full: you're losing items" : "§cYour stash is full", nearly ? 0xFFFFAA00 : 0xFFFF5555);
		if (sound.on()) chime(!nearly);
	}

	private static void chime(boolean full) {
		var player = Minecraft.getInstance().player;
		if (player != null) player.playSound(full ? SoundEvents.NOTE_BLOCK_BELL.value() : SoundEvents.NOTE_BLOCK_PLING.value(), 1, full ? .7f : 1.2f);
	}
}
