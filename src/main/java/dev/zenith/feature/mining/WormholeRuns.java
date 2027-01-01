package dev.zenith.feature.mining;

import dev.zenith.Config;
import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.feature.Panel;
import dev.zenith.feature.rift.Rift;
import dev.zenith.setting.ActionSetting;
import dev.zenith.setting.BoolSetting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Your wormhole runs: how many, how long they take, and how many an hour. */
public final class WormholeRuns extends Panel {
	/** Kept in the config. */
	public static final class Totals {
		public int runs, timed, cores;
		public long millis;
	}

	private static final Pattern CORE = Pattern.compile("^\\w{1,16} shattered the core\\. You received a Wormhole Core\\.(?: \\(?x\\d+\\)?)?$");
	private static final Pattern LEAD = Pattern.compile("^[^a-z]+");
	/** Out of the cave this long before a run is over: the sidebar blinks while the server moves you. */
	private static final long GONE = 3000;

	private final BoolSetting onlyRift = add(new BoolSetting("onlyRift", "Only in the Rift", "Shows it in the Rift and in wormholes, and nowhere else.", true));

	private Totals session = new Totals();
	/** Time in the Rift and its wormholes, which runs an hour are worked out from. */
	private long riftMillis;
	private long started, lastInside, lastTick;
	/** Whether the sidebar has named the cave this run; until it does, only changing world ends one. */
	private boolean named;
	private Object level;
	private int ticks;

	public WormholeRuns() {
		super("wormholeRuns", "Wormhole Runs", "Counts your wormhole runs this session and in total, with your average time inside and runs an hour. From Eclipse by StylerWKeys.", Category.MINING, true, .005f, .46f);
		add(new ActionSetting("reset", "Reset session", "Starts this session's count over. The total stays.", "Reset", this::restart));
	}

	void restart() {
		session = new Totals();
		riftMillis = 0;
	}

	Totals session() {
		return session;
	}

	private static Totals total() {
		return Config.get().wormholeRuns;
	}

	@Override
	public void init() {
		super.init();
		Chat.listen(l -> line(l.text().strip(), System.currentTimeMillis()));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(() -> end(System.currentTimeMillis())));
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.level == null || mc.player == null || ++ticks % 5 != 0) return;
			boolean moved = level != mc.level;
			level = mc.level;
			tick(inside(Area.sidebar()), Rift.clock() != null, moved, System.currentTimeMillis());
		});
	}

	static boolean inside(List<String> sidebar) {
		for (String line : sidebar) {
			String place = LEAD.matcher(line.toLowerCase(Locale.ROOT)).replaceFirst("").strip();
			if (place.indexOf(':') < 0 && place.matches("(?:[\\w'’]+ ){0,2}wormhole(?: cave)?(?: [•·].*)?")) return true;
		}
		return false;
	}

	void line(String line, long now) {
		if (!enabled()) return;
		// Said once as you arrive, right before the line about the core.
		if (line.startsWith("Return Portal • Walk into")) {
			if (started > 0 && now - started < 10_000) return;
			end(now);
			started = lastInside = now;
			named = false;
			session.runs++;
			total().runs++;
			Config.save();
		} else if (CORE.matcher(line).matches()) {
			session.cores++;
			total().cores++;
			Config.save();
		}
	}

	void tick(boolean inside, boolean rift, boolean moved, long now) {
		long passed = lastTick == 0 ? 0 : Math.clamp(now - lastTick, 0, 1000);
		lastTick = now;
		if (!enabled()) {
			started = 0;
			return;
		}
		if (rift || inside || started > 0) riftMillis += passed;
		if (started == 0) return;
		if (inside) {
			named = true;
			lastInside = now;
		} else if (named ? now - lastInside > GONE : moved && now - started > 10_000) end(named ? lastInside : now);
	}

	/** The run is over, as of the last moment inside. */
	private void end(long at) {
		if (started == 0) return;
		long took = Math.max(0, (named ? Math.min(at, lastInside) : at) - started);
		started = 0;
		session.timed++;
		session.millis += took;
		total().timed++;
		total().millis += took;
		Config.save();
	}

	static String clock(long ms) {
		long s = ms / 1000;
		return s >= 3600 ? s / 3600 + "h " + s / 60 % 60 + "m" : s / 60 + "m " + (s % 60 < 10 ? "0" : "") + s % 60 + "s";
	}

	@Override
	protected List<Row> rows(boolean sample) {
		if (sample) return List.of(new Row("This run", "4m 12s", 0xFFD58CFF), new Row("Runs", "3  §7(41 total)", -1), new Row("Runs an hour", "5.2", -1), new Row("Average time", "6m 40s", -1), new Row("Cores", "2  §7(28 total)", -1));
		if (onlyRift.on() && started == 0 && Rift.clock() == null || total().runs == 0) return List.of();
		List<Row> out = new ArrayList<>();
		if (started > 0) out.add(new Row("This run", clock(System.currentTimeMillis() - started), 0xFFD58CFF));
		out.add(new Row("Runs", session.runs + "  §7(" + total().runs + " total)", -1));
		// Under five minutes, one run would look like dozens an hour.
		if (session.runs > 0 && riftMillis >= 300_000) out.add(new Row("Runs an hour", String.format(Locale.ROOT, "%.1f", session.runs * 3_600_000d / riftMillis), -1));
		Totals timed = session.timed > 0 ? session : total();
		if (timed.timed > 0) out.add(new Row("Average time", clock(timed.millis / timed.timed), -1));
		if (total().cores > 0) out.add(new Row("Cores", session.cores + "  §7(" + total().cores + " total)", -1));
		return out;
	}
}
