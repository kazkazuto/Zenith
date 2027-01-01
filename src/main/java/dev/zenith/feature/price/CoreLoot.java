package dev.zenith.feature.price;

import dev.zenith.core.Chat;
import dev.zenith.feature.scene.Gamble;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Everything your Wormhole Cores have given you. Their Rift Powder is in the powder tracker. */
public final class CoreLoot extends Tracker {
	private static final Pattern OPENED = Pattern.compile("^WORMHOLE RUN • \\+[\\d,]+ Rift Powder.*$");
	private static final Pattern REWARD = Pattern.compile("^([\\d,]{1,9})× (.+?)(?: +\\(?x\\d+\\)?)*$");
	/** The rewards come right under the opening line; others' finds can land between them. */
	private static final long TOGETHER = 1000;

	private long readUntil;

	public CoreLoot() {
		super("coreLoot", "Wormhole Core Loot", "Wormhole Cores opened, everything they gave and what it's worth. Shows while you're opening them. From Eclipse by StylerWKeys.", "wormhole-cores.json");
		resets(() -> {});
	}

	@Override
	public void init() {
		super.init();
		Chat.listen(l -> {
			if (!enabled()) return;
			for (String raw : l.text().split("\\R")) line(raw.strip(), System.currentTimeMillis());
		});
	}

	@Override
	void swap(boolean on) {
		super.swap(on);
		readUntil = 0;
	}

	void line(String line, long now) {
		Matcher m;
		if (OPENED.matcher(line).matches()) {
			readUntil = now + TOGETHER;
			touch(now);
			count("opened", 1);
			save();
		} else if (now < readUntil && (m = REWARD.matcher(line)).matches()) drop(m.group(2), SatchelLoot.number(m.group(1)), now);
	}

	@Override
	List<String> known() {
		return Gamble.coreRewards();
	}

	@Override
	boolean countsUnknown() {
		return true;
	}

	@Override
	boolean active() {
		return recent();
	}

	@Override
	public float defaultX() {
		return .52f;
	}

	@Override
	public float defaultY() {
		return .02f;
	}

	@Override
	String title() {
		return "Wormhole Cores §8· §7" + view.get().label;
	}

	@Override
	List<Row> rows() {
		Stats s = shown();
		Valuation value = valueDrops(s.drops);
		int opened = s.count("opened");
		List<Row> out = new ArrayList<>();
		out.add(new Row("Opened", String.format("%,d", opened), WHITE));
		out.addAll(value.rows());
		out.add(Row.divider());
		out.add(new Row("Worth", signed(value.total()), GREEN));
		out.add(new Row("Per core", opened == 0 ? "..." : signed(value.total() / opened), GREEN));
		return out;
	}

	@Override
	List<Row> sample() {
		return List.of(new Row("Opened", "3", WHITE), new Row("Flawless Amethyst", "18M", GOLD, "Flawless Amethyst", 2), new Row("Fine Voidglass", "2.4M", GOLD, "Fine Voidglass", 7),
				Row.divider(), new Row("Worth", "+20.4M", GREEN), new Row("Per core", "+6.8M", GREEN));
	}
}
