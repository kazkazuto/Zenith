package dev.zenith.feature.price;

import dev.zenith.core.Area;
import dev.zenith.core.Chat;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The Disturbed: goop placed, fights, what it dropped and the top three rewards, less the goop. */
public final class DisturbedProfit extends Tracker {
	private static final Pattern DROPPED = Pattern.compile("^THE DISTURBED DROPPED(?: \\(x\\d+\\))?$");
	private static final Pattern REWARD = Pattern.compile("^ {2,}(.+?)(?: \\(x\\d+\\))?$");
	private static final Pattern TOP = Pattern.compile("^\\+([\\d,]+) Crypt Cache, ([\\d,]+) Rift Goo and ([\\d,]+) Gelatinous Membranes \\(top three\\)");
	private static final Pattern PLACED = Pattern.compile("^(?:✦ )?(?:\\[[^\\]]+] )?(\\w{1,16}) squeezes the goop into the altar\\.");
	private static final Pattern DAMAGE = Pattern.compile("^Your Damage: [\\d,.]+ \\(");
	private boolean reading;
	/** When a fight was last seen starting, so its damage line counts it (other bosses print one too). */
	private long wokeAt;

	public DisturbedProfit() {
		super("disturbedTracker", "Disturbed Profit", "Goop placed, the Disturbed's drops and rewards, and the profit after the goop. Shows while you're fighting it.", "disturbed.json");
		resets(() -> {
		});
	}

	@Override
	public void init() {
		super.init();
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (enabled() && dev.zenith.feature.rift.Rift.disturbedActive()) {
				wokeAt = System.currentTimeMillis();
				touch(wokeAt);
			}
		});
		Chat.listen(l -> {
			for (String raw : l.component().getString().replaceAll("§.", "").split("\\R")) {
				if (enabled()) line(raw, System.currentTimeMillis());
				else unwatched(raw);
			}
		});
	}

	void line(String raw, long now) {
		String line = raw.strip();
		Matcher m = REWARD.matcher(raw.stripTrailing());
		if (reading && m.matches()) {
			// The meter's note rides along with the drops.
			if (!m.group(1).startsWith("RNG METER")) Loot.add(this, m.group(1), now);
			return;
		}
		reading = false;
		if (DROPPED.matcher(line).matches()) {
			reading = true;
			touch(now);
			expect(now, 8_000);
		} else if ((m = TOP.matcher(line)).find()) {
			Loot.add(this, m.group(1) + " Crypt Cache", now);
			Loot.add(this, m.group(2) + " Rift Goo", now);
			Loot.add(this, m.group(3) + " Gelatinous Membrane", now);
		} else if ((m = PLACED.matcher(line)).find()) {
			wokeAt = now;
			var player = Minecraft.getInstance().player;
			if (player == null || !player.getGameProfile().name().equalsIgnoreCase(m.group(1))) return;
			touch(now);
			// Placing one takes it out of the Rift Sack.
			SackCheck.counted(null, "Goop", -1);
			if (checksSacks()) SackCheck.reading(SackCheck.RIFT);
			count("goop", 1);
			save();
		} else if (line.contains("has woken something under the altar")) {
			wokeAt = now;
		} else if (DAMAGE.matcher(line).find() && now - wokeAt < 600_000) {
			wokeAt = 0;
			touch(now);
			expect(now, 8_000);
			count("fights", 1);
			save();
		}
	}

	/** With the panel off, the fight's Goop is still noted, so the zealot tracker never takes it for its own. */
	private void unwatched(String raw) {
		Matcher m = REWARD.matcher(raw.stripTrailing());
		if (reading && m.matches()) {
			dev.zenith.core.Drops.Drop d = dev.zenith.core.Drops.item(m.group(1));
			if (d != null && d.item().equalsIgnoreCase("Goop")) SackCheck.counted(null, "Goop", d.count());
			return;
		}
		reading = DROPPED.matcher(raw.strip()).matches();
	}

	@Override
	List<String> known() {
		return List.of("Rift Goo", "Gelatinous Membrane", "Crypt Cache", "Goop", "Habanero Pepper", "Training Weights", "Rift Shard", "Spicy Wart",
				"Primordial Ooze", "Heart of the Disturbed", "Rift Hourglass", "Corrupted Core", "The Art of War", "Implosion Scroll", "Necron's Handle");
	}

	@Override
	boolean countsUnknown() {
		return true;
	}

	@Override
	boolean active() {
		return dev.zenith.feature.rift.Rift.clock() != null && (dev.zenith.feature.rift.Rift.disturbedActive() || recent());
	}

	@Override
	String title() {
		return "Disturbed §8· §7" + view.get().label;
	}

	@Override
	List<Row> rows() {
		Stats s = shown();
		double goop = price("Goop") * s.count("goop"), profit = worth(s.drops) - goop;
		List<Row> out = new ArrayList<>();
		out.add(new Row("Fights", Integer.toString(s.count("fights")), WHITE));
		addActivityRate(out, "Fights per hour", s.count("fights"), s.activeMs);
		out.add(new Row("Goop placed", Integer.toString(s.count("goop")), WHITE));
		out.addAll(dropRows(s.drops));
		out.add(Row.divider());
		out.add(new Row("Goop cost", signed(-goop), RED));
		out.add(new Row("Profit", signed(profit), profit < 0 ? RED : GREEN));
		out.add(new Row("Per hour", hourly(profit, s.activeMs), profit < 0 ? RED : GREEN));
		return out;
	}

	@Override
	List<Row> sample() {
		return List.of(new Row("Fights", "12", WHITE), new Row("Goop placed", "5", WHITE),
				new Row("Necron's Handle", "100B", GOLD, "Necron's Handle", 1), new Row("Rift Goo", "6.2M", GOLD, "Rift Goo", 168), Row.divider(),
				new Row("Goop cost", "-20M", RED), new Row("Profit", "+100B", GREEN), new Row("Per hour", "+200B", GREEN));
	}
}
