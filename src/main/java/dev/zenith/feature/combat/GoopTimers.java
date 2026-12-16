package dev.zenith.feature.combat;

import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Text;
import dev.zenith.feature.Panel;
import dev.zenith.setting.BoolSetting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Countdowns for the Disturbed: its next form, when it can be summoned again, and how long your Goop Bait lasts. */
public final class GoopTimers extends Panel {
	private static final Pattern PLACED = Pattern.compile("^(?:✦ )?(?:\\[[^\\]]+] )?\\w{1,16} squeezes the goop into the altar\\.$");
	private static final Pattern BAIT_USED = Pattern.compile("^The bait sinks in\\..*for\\s+(\\d{1,3}) minutes?\\.$", Pattern.CASE_INSENSITIVE);
	private static final Pattern BAIT_TAB = Pattern.compile("^\\h*Goop\\h+Bait\\h*:\\h*(\\d{1,3}):([0-5]\\d)\\h*$", Pattern.CASE_INSENSITIVE);
	/** After a fight ends, the altar takes another goop this much later. */
	private static final long PLACE_AFTER = 6_000, PLACE_SHOWN = 5_000;

	private final BoolSetting form = add(new BoolSetting("form", "Next form", "Counts down to the Disturbed's next form.", true));
	private final BoolSetting place = add(new BoolSetting("place", "Placement", "Counts down to when goop can be placed for the Disturbed again.", true));
	private final BoolSetting bait = add(new BoolSetting("bait", "Goop Bait timer", "How long your Goop Bait has left.", true));
	private final BoolSetting remind = add(new BoolSetting("remind", "Goop Bait reminder", "A title and a ping when your bait is about to run out.", true));

	private String next;
	private long due, endedAt, baitUntil;
	private boolean reminded;
	private int ticks;

	public GoopTimers() {
		super("goopTimers", "Disturbed Timers", "The Disturbed's next form, placement and Goop Bait countdowns, with a reminder.", Category.COMBAT, true, 0.44f, 0.28f);
	}

	@Override
	public void init() {
		super.init();
		Chat.listen(l -> line(l.text().strip()));
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++ticks % 20 == 0) readTab(mc);
			long left = baitUntil - System.currentTimeMillis();
			if (!enabled() || !remind.on() || reminded || baitUntil == 0 || left > 5_000 || mc.player == null) return;
			reminded = true;
			mc.player.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 1f, 1.4f);
			mc.gui.setTimes(3, 50, 10);
			mc.gui.setSubtitle(Component.literal("§7use another one"));
			mc.gui.setTitle(Component.literal("§aGOOP BAIT"));
		});
	}

	private void readTab(Minecraft mc) {
		if (!enabled() || mc.getConnection() == null) return;
		for (PlayerInfo p : mc.getConnection().getListedOnlinePlayers()) {
			if (p.getTabListDisplayName() == null) continue;
			Matcher m = BAIT_TAB.matcher(Text.plain(p.getTabListDisplayName()));
			if (m.find()) bait((Integer.parseInt(m.group(1)) * 60L + Integer.parseInt(m.group(2))) * 1000);
		}
	}

	private void bait(long left) {
		if (left <= 0) return;
		long until = System.currentTimeMillis() + left;
		if (until > baitUntil + 3_000) reminded = false;
		baitUntil = until;
	}

	private void in(String what, long ms) {
		next = what;
		due = System.currentTimeMillis() + ms;
	}

	private void line(String line) {
		Matcher m = BAIT_USED.matcher(line);
		if (m.matches()) bait(Long.parseLong(m.group(1)) * 60_000);
		else if (PLACED.matcher(line).matches()) {
			endedAt = 0;
			in("Rift Slime", 31_300);
		} else if (line.equals("The ground is shaking...")) in("Rift Slime", 15_500);
		else if (line.equals("??? ...under you...")) in("Rift Corruptor", 12_000);
		else if (line.equals("It drags you under...")) in("Rift Corruptor", 4_000);
		else if (line.equals("It spits you back out.")) in("Rift Corruptor", 1_000);
		else if (line.equals("It stops moving.")) in("The Disturbed", 7_000);
		else if (line.equals("The rift swallows everything.")) in("The Disturbed", 2_000);
		else if (line.equals("The rift falls silent.")) {
			next = null;
			endedAt = System.currentTimeMillis();
		}
	}

	@Override
	protected List<Row> rows(boolean sample) {
		if (sample) return List.of(new Row("Rift Slime", "9s", 0xFFFFFFFF), new Row("Goop Bait", "4m12s", 0xFF55FF55));
		List<Row> out = new ArrayList<>();
		long now = System.currentTimeMillis();
		if (Area.place() != Area.Place.RIFT && Area.place() != Area.Place.UNKNOWN) return out;
		if (form.on() && next != null && due > now) out.add(new Row(next, time(due - now), due - now < 3_000 ? 0xFFFF5555 : 0xFFFFFFFF));
		if (place.on() && endedAt != 0 && now - endedAt < PLACE_AFTER + PLACE_SHOWN) {
			long left = endedAt + PLACE_AFTER - now;
			out.add(left > 0 ? new Row("Disturbed cooldown", time(left), 0xFFFFFFFF) : new Row("Place goop", "now", 0xFF55FF55));
		}
		if (bait.on() && baitUntil > now) out.add(new Row("Goop Bait", time(baitUntil - now), baitUntil - now < 30_000 ? 0xFFFF5555 : 0xFF55FF55));
		return out;
	}
}
