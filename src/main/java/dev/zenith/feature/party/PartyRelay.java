package dev.zenith.feature.party;

import com.google.gson.*;
import dev.zenith.Zenith;
import dev.zenith.share.Looks;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;

import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.concurrent.*;

/** The live line to the party board. Open only while it's needed; everything heard is handed to the game thread. */
final class PartyRelay {
	enum State {OFF, CONNECTING, LIVE, WAITING}

	private static final long[] WAITS = {1000, 2000, 5000, 10_000, 30_000, 60_000};
	/** Another place to connect to, for tests. */
	static volatile String address = "wss://zenith-party.limmyxo1.workers.dev/live", testName;
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
	private static final ExecutorService LINE = Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("Zenith party finder").factory());

	private static volatile State state = State.OFF;
	private static volatile String why = "";
	private static volatile WebSocket socket;
	private static volatile long heard, pinged, retryAt;
	private static int failures;

	private PartyRelay() {
	}

	static State state() {
		return state;
	}

	static String why() {
		return why;
	}

	/** Called often with whether anybody needs the board. */
	static void tick(boolean wanted) {
		long now = Util.getMillis();
		if (!wanted) {
			if (state != State.OFF) close();
			return;
		}
		if (state == State.OFF || state == State.WAITING && now >= retryAt) {
			state = State.CONNECTING;
			LINE.execute(PartyRelay::connect);
		} else if (state == State.LIVE) {
			if (now - heard > 75_000) dropped(socket, "the connection went quiet");
			else if (now - pinged > 30_000) {
				pinged = now;
				text("ping");
			}
		}
	}

	static void retry() {
		failures = 0;
		if (state == State.WAITING) retryAt = 0;
	}

	static void close() {
		WebSocket was = socket;
		socket = null;
		state = State.OFF;
		why = "";
		if (was != null) LINE.execute(() -> {
			try {
				was.sendClose(WebSocket.NORMAL_CLOSURE, "").get(2, TimeUnit.SECONDS);
			} catch (Exception e) {
				was.abort();
			}
		});
	}

	static void send(String type, Object... more) {
		JsonObject o = new JsonObject();
		o.addProperty("t", type);
		for (int i = 0; i + 1 < more.length; i += 2) o.add((String) more[i], PartyFinder.GSON.toJsonTree(more[i + 1]));
		text(o.toString());
	}

	private static void text(String words) {
		WebSocket to = socket;
		if (to == null) return;
		LINE.execute(() -> {
			try {
				to.sendText(words, true).get(8, TimeUnit.SECONDS);
			} catch (Exception e) {
				dropped(to, "sending failed");
			}
		});
	}

	private static void connect() {
		if (state != State.CONNECTING) return;
		try {
			String token = testName != null ? testName : Looks.session();
			WebSocket made = HTTP.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(8)).header("User-Agent", dev.zenith.cape.Capes.AGENT).header("Authorization", "Bearer " + token)
				.buildAsync(URI.create(address), new Ear()).get(12, TimeUnit.SECONDS);
			if (state != State.CONNECTING) {
				made.abort();
				return;
			}
			socket = made;
			heard = pinged = Util.getMillis();
			why = "";
			state = State.LIVE;
		} catch (Exception e) {
			Throwable t = e;
			while (t.getCause() != null && !(t instanceof WebSocketHandshakeException)) t = t.getCause();
			int code = t instanceof WebSocketHandshakeException h ? h.getResponse().statusCode() : 0;
			if (code == 401) Looks.expired();
			Zenith.LOG.debug("Party finder couldn't connect", e);
			lost(code == 404 || code == 530 ? "The party finder isn't running yet" : code == 401 ? "Signing in again…" : "Couldn't reach the party finder");
		}
	}

	private static void dropped(WebSocket from, String reason) {
		if (from == null || from != socket) return;
		socket = null;
		from.abort();
		Zenith.LOG.debug("Party finder: {}", reason);
		lost("Reconnecting…");
	}

	private static synchronized void lost(String words) {
		if (state == State.OFF) return;
		why = words;
		retryAt = Util.getMillis() + WAITS[Math.min(failures++, WAITS.length - 1)];
		state = State.WAITING;
	}

	private static final class Ear implements WebSocket.Listener {
		private final StringBuilder parts = new StringBuilder();

		@Override
		public CompletionStage<?> onText(WebSocket from, CharSequence data, boolean last) {
			heard = Util.getMillis();
			if (parts.length() < 2_000_000) parts.append(data);
			if (last) {
				String all = parts.toString();
				parts.setLength(0);
				if (!all.equals("pong")) try {
					JsonObject o = JsonParser.parseString(all).getAsJsonObject();
					Minecraft.getInstance().execute(() -> {
						failures = 0;
						PartyFinder.hear(o);
					});
				} catch (RuntimeException e) {
					Zenith.LOG.debug("Party finder sent something odd", e);
				}
			}
			from.request(1);
			return null;
		}

		@Override
		public CompletionStage<?> onClose(WebSocket from, int code, String reason) {
			// Signed in from another game: leave that one be for a while.
			if (code == 4000) failures = WAITS.length - 1;
			dropped(from, "closed " + code);
			return null;
		}

		@Override
		public void onError(WebSocket from, Throwable error) {
			dropped(from, String.valueOf(error));
		}
	}
}
