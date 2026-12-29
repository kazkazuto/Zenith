package dev.zenith.feature.price;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.zenith.Zenith;
import dev.zenith.profile.Http;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/** Item prices from DSM (dsmnet.xyz): what cosmetics go for, and how often anything really sells. */
public final class Dsm {
	private static final long KEEP = 600_000L;
	private static final int AT_ONCE = 50;
	private static final Map<String, Price> KNOWN = new ConcurrentHashMap<>();
	private static final Set<String> ASKING = ConcurrentHashMap.newKeySet();

	/** @param volume sales a day */
	public record Price(double now, double recent, double monthly, double volume, long at) {
		/** What it last went for, unless one is up for less. 0 when nobody knows. */
		public double value() {
			double sold = recent > 0 ? recent : monthly;
			return sold > 0 && now > 0 ? Math.min(sold, now) : Math.max(sold, now);
		}

		/** What it last went for, and 0 for one that has only ever been put up. */
		public double sold() {
			return volume <= 0 && monthly <= 0 ? 0 : recent > 0 ? recent : monthly;
		}
	}

	private Dsm() {
	}

	/** Null until it has been asked for. */
	public static Price of(String id) {
		return KNOWN.get(id);
	}

	private static final Map<String, Long> WANTED = new ConcurrentHashMap<>();
	private static final Set<String> QUEUE = ConcurrentHashMap.newKeySet();

	/** What an item last sold for, or 0 until that's known. Safe to call every frame: whatever is wanted within a moment goes in one question. */
	public static double last(String id) {
		Price known = KNOWN.get(id);
		long now = System.currentTimeMillis(), before = WANTED.getOrDefault(id, 0L);
		if ((known == null || now - known.at > KEEP) && now - before > 60_000L) {
			WANTED.put(id, now);
			boolean first = QUEUE.isEmpty();
			QUEUE.add(id);
			if (first) CompletableFuture.delayedExecutor(200, java.util.concurrent.TimeUnit.MILLISECONDS).execute(() -> {
				List<String> all = List.copyOf(QUEUE);
				all.forEach(QUEUE::remove);
				ask(all);
			});
		}
		return known == null ? 0 : known.sold();
	}

	/** Asks for the ones not known, or known for too long. Done when the answers are in, or when it can't be reached. */
	public static CompletableFuture<Void> ask(Collection<String> ids) {
		long now = System.currentTimeMillis();
		List<String> need = ids.stream().filter(id -> id.matches("[a-z0-9_]+")).distinct()
				.filter(id -> !(KNOWN.get(id) instanceof Price p) || now - p.at > KEEP).filter(ASKING::add).toList();
		List<CompletableFuture<?>> all = new ArrayList<>();
		for (int i = 0; i < need.size(); i += AT_ONCE) {
			List<String> part = need.subList(i, Math.min(need.size(), i + AT_ONCE));
			all.add(Http.get("https://dsmnet.xyz/api/v1/prices?ids=" + String.join(",", part)).thenAccept(json -> read(json.getAsJsonObject(), part)).handle((ok, e) -> {
				if (e != null) Zenith.LOG.debug("DSM prices failed: {}", e.getMessage());
				part.forEach(ASKING::remove);
				return null;
			}));
		}
		return CompletableFuture.allOf(all.toArray(CompletableFuture[]::new));
	}

	static void read(JsonObject json, List<String> asked) {
		long at = System.currentTimeMillis();
		for (String id : asked) {
			JsonObject o = json.get(id) instanceof JsonObject found ? found : new JsonObject();
			KNOWN.put(id, new Price(number(o, "now"), number(o, "recent"), number(o, "monthly"), number(o, "volume"), at));
		}
	}

	private static double number(JsonObject o, String key) {
		return o.get(key) instanceof JsonPrimitive p && p.isNumber() ? Math.max(0, p.getAsDouble()) : 0;
	}
}
