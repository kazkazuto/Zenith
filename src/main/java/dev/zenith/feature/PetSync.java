package dev.zenith.feature;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.cape.Capes;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Tells the Zenith server which head pet you have, and fetches everyone else's, the same way capes are shared. */
public final class PetSync {
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
	private static final Map<String, String> OTHERS = new ConcurrentHashMap<>();
	private static String published = null;
	private static long lastPoll, lastTry;

	private PetSync() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(PetSync::tick);
		ClientPlayConnectionEvents.JOIN.register((h, s, mc) -> {
			published = null;
			lastPoll = 0;
		});
		ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> OTHERS.clear());
	}

	/** The head pet another player has, or null. */
	public static String of(UUID id) {
		return OTHERS.get(id.toString().replace("-", ""));
	}

	/** What gets shared for a pet key: built-in and shared-list pets only, since others can't see your own files. */
	private static String shareable(String key) {
		if (!Config.get().shareHeadPet || key == null || key.isEmpty()) return "";
		if (key.contains("local:")) return "";
		return key;
	}

	private static void tick(Minecraft mc) {
		if (mc.player == null) return;
		long now = Util.getMillis();
		if (now - lastPoll > 60_000) {
			lastPoll = now;
			run("Zenith pet sync", PetSync::pollOthers);
		}
		String mine = shareable(Config.get().headPet);
		if (!mine.equals(published) && now - lastTry > 15_000) {
			lastTry = now;
			run("Zenith pet publish", () -> publish(mine));
		}
	}

	private static void run(String name, Runnable r) {
		Thread t = new Thread(r, name);
		t.setDaemon(true);
		t.start();
	}

	private static void pollOthers() {
		try {
			HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(Capes.WORKER + "/pets")).timeout(Duration.ofSeconds(10)).header("User-Agent", "Zenith").GET().build(),
					HttpResponse.BodyHandlers.ofString());
			if (r.statusCode() != 200) return;
			JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
			Map<String, String> fresh = new HashMap<>();
			for (String k : o.keySet()) {
				JsonObject v = o.getAsJsonObject(k);
				if (v.has("pet")) fresh.put(k, v.get("pet").getAsString());
			}
			OTHERS.clear();
			OTHERS.putAll(fresh);
		} catch (Exception e) {
			Zenith.LOG.debug("Pet sync failed", e);
		}
	}

	private static void publish(String pet) {
		try {
			Minecraft mc = Minecraft.getInstance();
			var user = mc.getUser();
			HttpResponse<String> n = HTTP.send(HttpRequest.newBuilder(URI.create(Capes.WORKER + "/nonce")).timeout(Duration.ofSeconds(10)).header("User-Agent", "Zenith").GET().build(),
					HttpResponse.BodyHandlers.ofString());
			if (n.statusCode() != 200) return;
			String serverId = JsonParser.parseString(n.body()).getAsJsonObject().get("serverId").getAsString();
			mc.services().sessionService().joinServer(user.getProfileId(), user.getAccessToken(), serverId);
			JsonObject body = new JsonObject();
			body.addProperty("username", user.getName());
			body.addProperty("serverId", serverId);
			body.addProperty("pet", pet);
			HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(Capes.WORKER + "/pet")).timeout(Duration.ofSeconds(15)).header("User-Agent", "Zenith")
					.header("content-type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString())).build(), HttpResponse.BodyHandlers.ofString());
			if (r.statusCode() == 200) {
				published = pet;
				lastPoll = 0;
			}
		} catch (Exception e) {
			Zenith.LOG.debug("Pet publish failed", e);
		}
	}
}
