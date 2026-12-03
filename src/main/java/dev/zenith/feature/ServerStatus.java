package dev.zenith.feature;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.util.Util;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Whether DragSim is up and how many are on, for the Quick Join button. Read from the public mcsrvstat.us API (which
 * pings the server for us and caches for a minute or so), at most once a minute, in the background.
 */
public final class ServerStatus {
	private static final String API = "https://api.mcsrvstat.us/3/" + QuickJoin.ADDRESS;
	private static final long REFRESH_MS = 60_000;

	/** null while unknown. */
	private static volatile Boolean online;
	private static volatile int players = -1, max = -1;
	private static long lastFetch = -REFRESH_MS;
	private static volatile boolean fetching;

	private ServerStatus() {
	}

	/** Fetches again if the last answer is over a minute old. */
	public static void refresh() {
		if (fetching || Util.getMillis() - lastFetch < REFRESH_MS) return;
		fetching = true;
		lastFetch = Util.getMillis();
		HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build();
		HttpRequest request = HttpRequest.newBuilder(URI.create(API)).timeout(Duration.ofSeconds(8)).header("User-Agent", "Zenith").GET().build();
		client.sendAsync(request, HttpResponse.BodyHandlers.ofString()).whenComplete((response, error) -> {
			fetching = false;
			if (error != null || response.statusCode() != 200) return;
			try {
				JsonObject o = JsonParser.parseString(response.body()).getAsJsonObject();
				online = o.has("online") && o.get("online").getAsBoolean();
				if (o.has("players") && o.get("players").isJsonObject()) {
					JsonObject p = o.getAsJsonObject("players");
					players = p.has("online") ? p.get("online").getAsInt() : -1;
					max = p.has("max") ? p.get("max").getAsInt() : -1;
				}
			} catch (Exception ignored) {
				// keep what we had
			}
		});
	}

	/** "● 214 online", "● Offline", or "Checking…". */
	public static String line() {
		if (online == null) return "§7Checking…";
		if (!online) return "§c● §7Offline";
		return "§a● §f" + (players < 0 ? "Online" : players + " §7online");
	}
}
