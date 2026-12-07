package dev.zenith.feature.fun;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.cape.Capes;
import dev.zenith.ui.Anim;
import dev.zenith.ui.Draw;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.function.Consumer;

/**
 * Dev hour: staff boost everyone's pirate token odds (2x, 5x, 10x...), for a set time or until they turn it off. Set
 * through the Zenith Worker, so every Zenith user gets the boost at once. A gold pop-up announces it, and a small badge
 * at the top of the screen shows the boost and the time left (∞ when it has no end).
 */
public final class DevHour {
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
	private static final long POLL_MS = 30_000, POPUP_MS = 6_000;
	private static final Sfx SFX = new Sfx();

	/** What the Worker last said: whether it's on, the boost, when it ends (0 = no end), and our clock's offset from the Worker's. */
	private static volatile boolean active;
	private static volatile double mult = 1;
	private static volatile long end, skew;
	private static volatile String mode = "off";
	private static long lastPoll, popupAt = -1;
	private static boolean wasActive;
	private static volatile boolean polling;

	private DevHour() {
	}

	public static void init() {
		dev.zenith.ui.Hud.register(new Badge());
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			long now = Util.getMillis();
			if (now - lastPoll > POLL_MS && !polling) {
				lastPoll = now;
				polling = true;
				Thread t = new Thread(DevHour::poll, "Zenith dev hour");
				t.setDaemon(true);
				t.start();
			}
			boolean on = active();
			if (on && !wasActive && Config.get().devHourPopup) announce();
			wasActive = on;
		});
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(Zenith.ID, "dev_hour"), (g, d) -> draw(g));
	}

	/** Whether dev hour is on right now (a timed one ends by our own clock too, between polls). */
	public static boolean active() {
		if (!active) return false;
		return end == 0 || System.currentTimeMillis() + skew < end;
	}

	/** The boost on pirate token odds now: 1 outside dev hour. */
	public static double boost() {
		return active() ? mult : 1;
	}

	/** The pirate token's odds now, as the N in 1 in N. */
	public static int odds() {
		return odds(boost());
	}

	public static int odds(double boost) {
		return (int) Math.max(1, Math.round(PirateToken.ODDS / Math.max(1, boost)));
	}

	public static String mode() {
		return mode;
	}

	/** Time left, as 1:23:45 or 12:05, or ∞ with no end. */
	public static String left() {
		if (end == 0) return "∞";
		long ms = Math.max(0, end - (System.currentTimeMillis() + skew));
		long s = ms / 1000, h = s / 3600, m = s / 60 % 60;
		return h > 0 ? String.format("%d:%02d:%02d", h, m, s % 60) : String.format("%d:%02d", m, s % 60);
	}

	public static String boostLabel(double b) {
		return b == Math.floor(b) ? (int) b + "x" : b + "x";
	}

	private static void poll() {
		try {
			HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(Capes.WORKER + "/devhour")).timeout(Duration.ofSeconds(10)).header("User-Agent", "Zenith").GET().build(),
					HttpResponse.BodyHandlers.ofString());
			if (r.statusCode() != 200) return;
			JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
			skew = o.get("now").getAsLong() - System.currentTimeMillis();
			mult = o.get("mult").getAsDouble();
			end = o.has("end") ? o.get("end").getAsLong() : 0;
			mode = o.has("mode") ? o.get("mode").getAsString() : "off";
			if ("always".equals(mode)) end = 0;
			active = o.get("active").getAsBoolean();
		} catch (Exception e) {
			Zenith.LOG.debug("Dev hour unavailable", e);
		} finally {
			polling = false;
		}
	}

	/** Asks again soon (after changing it). */
	public static void refresh() {
		lastPoll = 0;
	}

	/**
	 * Sets dev hour for everyone (staff only; the Worker checks): {@code mode} off, always or timed, with the boost and,
	 * for timed, the start and end (ms since 1970). {@code done} gets the outcome to show.
	 */
	public static void set(String mode, double boost, long start, long end, Consumer<String> done) {
		Thread t = new Thread(() -> {
			try {
				Minecraft mc = Minecraft.getInstance();
				var user = mc.getUser();
				HttpResponse<String> n = HTTP.send(HttpRequest.newBuilder(URI.create(Capes.WORKER + "/nonce")).timeout(Duration.ofSeconds(10)).header("User-Agent", "Zenith").GET().build(),
						HttpResponse.BodyHandlers.ofString());
				if (n.statusCode() != 200) {
					done.accept("Couldn't reach the Zenith server");
					return;
				}
				String serverId = JsonParser.parseString(n.body()).getAsJsonObject().get("serverId").getAsString();
				mc.services().sessionService().joinServer(user.getProfileId(), user.getAccessToken(), serverId);
				JsonObject body = new JsonObject();
				body.addProperty("username", user.getName());
				body.addProperty("serverId", serverId);
				body.addProperty("mode", mode);
				body.addProperty("mult", boost);
				body.addProperty("start", start - skew);
				body.addProperty("end", end - skew);
				HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(Capes.WORKER + "/devhour")).timeout(Duration.ofSeconds(15)).header("User-Agent", "Zenith")
						.header("content-type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString())).build(), HttpResponse.BodyHandlers.ofString());
				JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
				if (r.statusCode() == 200) done.accept("Dev hour updated for everyone");
				else if (r.statusCode() == 404) done.accept("The Zenith server doesn't have dev hour yet (update the Worker)");
				else done.accept(o.has("error") ? o.get("error").getAsString() : "Couldn't change dev hour (" + r.statusCode() + ")");
				refresh();
			} catch (Exception e) {
				done.accept("Couldn't change dev hour: " + e.getMessage());
			}
		}, "Zenith dev hour set");
		t.setDaemon(true);
		t.start();
	}

	// ------------------------------------------------------------------ drawing

	/** A preview of the pop-up (staff, from the menu): shown even while dev hour is off, with the boost they've picked. */
	private static boolean preview;

	public static void announce() {
		preview = !active();
		popupAt = Util.getMillis();
		SFX.start(popupAt, List.of(
				new Sfx.Cue(0, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.1f, 0.9f),
				new Sfx.Cue(0, SoundEvents.BEACON_ACTIVATE, 1.4f, 0.7f),
				new Sfx.Cue(200, SoundEvents.NOTE_BLOCK_BELL.value(), 1.0f, 0.8f),
				new Sfx.Cue(330, SoundEvents.NOTE_BLOCK_BELL.value(), 1.26f, 0.8f),
				new Sfx.Cue(460, SoundEvents.NOTE_BLOCK_BELL.value(), 1.5f, 0.8f),
				new Sfx.Cue(620, SoundEvents.AMETHYST_BLOCK_CHIME, 1.6f, 1f)));
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && !preview)
			mc.player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§6§l✦ DEV HOUR! §r§ePirate token odds are §6§l" + boostLabel(boost())
					+ "§r§e for " + (end == 0 ? "§6∞" : "§6" + left()) + "§e: §f1 in " + String.format("%,d", odds())));
	}

	private static void draw(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.options.hideGui) return;
		long now = Util.getMillis();
		SFX.tick(now);
		Font font = mc.font;
		int w = g.guiWidth();
		boolean on = active();
		if (popupAt >= 0) {
			long t = now - popupAt;
			if (t > POPUP_MS || !on && !preview) popupAt = -1;
			else popup(g, font, w, t);
		}
	}

	/** The badge as a HUD element, so it can be moved and resized in the HUD editor. */
	private static final class Badge implements dev.zenith.ui.Hud.Element {
		public String id() {
			return "devhour";
		}

		public String name() {
			return "Dev hour badge";
		}

		public float defaultX() {
			return 0.43f;
		}

		public float defaultY() {
			return 0.008f;
		}

		private static String text(boolean sample) {
			return sample && !active() ? "✦ DEV HOUR 5x  ∞" : "✦ DEV HOUR " + boostLabel(boost()) + "  " + left();
		}

		public int[] size(boolean sample) {
			boolean show = sample || active() && Config.get().devHourBadge && popupAt < 0 && !Minecraft.getInstance().options.hideGui;
			return show ? new int[]{Minecraft.getInstance().font.width(text(sample)) + 14, 15} : null;
		}

		public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
			badge(g, Minecraft.getInstance().font, x, y, text(sample), Util.getMillis());
		}
	}

	/** The big gold banner sliding down from the top. */
	private static void popup(GuiGraphicsExtractor g, Font font, int w, long t) {
		float in = t < 400 ? outBack(t / 400f) : 1f;
		float a = t > POPUP_MS - 500 ? (POPUP_MS - t) / 500f : Math.min(1f, t / 150f);
		int bw = 230, bh = 58, x = (w - bw) / 2, y = Math.round(-bh + (bh + 22) * in);
		// Glow and the gold plate with a darker rim.
		for (int k = 4; k >= 1; k--) Draw.round(g, x - k * 3, y - k * 3, bw + k * 6, bh + k * 6, 10 + k * 3, Anim.withAlpha(0xFFFFC233, 0.06f * a));
		Draw.round(g, x - 2, y - 2, bw + 4, bh + 4, 10, Anim.withAlpha(0xFF7A4A06, a));
		for (int r = 0; r < bh; r++) {
			int col = Anim.lerpColor(0xFFFFE27A, 0xFFD48A12, r / (float) bh);
			int inset = r < 8 ? 8 - (int) Math.round(Math.sqrt(64 - (8 - r) * (8 - r))) : r > bh - 9 ? 8 - (int) Math.round(Math.sqrt(64 - (r - bh + 9) * (r - bh + 9))) : 0;
			Draw.rect(g, x + inset, y + r, bw - inset * 2, 1, Anim.withAlpha(col, a));
		}
		// A shine crossing the plate.
		float s = (t % 1600) / 900f;
		if (s < 1) for (int r = 0; r < bh; r++) {
			int sx = Math.round(x + s * (bw + 40) - 20 + r / 2f);
			if (sx > x + 4 && sx < x + bw - 6) Draw.rect(g, sx, y + r, 4, 1, Anim.withAlpha(0xFFFFFFFF, 0.35f * a));
		}
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(w / 2f, y + 9);
		pose.scale(2f, 2f);
		String title = "✦ DEV HOUR ✦";
		Draw.text(g, font, title, -font.width(title) / 2 + 1, 1, Anim.withAlpha(0xFF6B3A00, a));
		Draw.text(g, font, title, -font.width(title) / 2, 0, Anim.withAlpha(0xFFFFFFFF, a));
		pose.popMatrix();
		double b = preview ? Config.get().devHourBoost : boost();
		String line = "Pirate token odds " + boostLabel(b) + "  ·  1 in " + String.format("%,d", odds(b));
		Draw.textCentered(g, font, line, w / 2, y + 32, Anim.withAlpha(0xFF4A2800, a));
		String time = preview ? ("always".equals(Config.get().devHourMode) ? "∞" : Config.get().devHourMinutes + " min") : end == 0 ? "∞" : left() + " left";
		Draw.textCentered(g, font, time, w / 2, y + 44, Anim.withAlpha(0xFF6B3A00, a));
	}

	/** The small badge that stays while it's on, its top left at (x, y). */
	private static void badge(GuiGraphicsExtractor g, Font font, int x, int y, String text, long now) {
		int tw = font.width(text) + 12;
		float pulse = 0.75f + 0.25f * (float) Math.sin(now / 400.0);
		Draw.round(g, x, y, tw + 2, 15, 5, Anim.withAlpha(0xFF7A4A06, 0.9f));
		Draw.round(g, x + 1, y + 1, tw, 13, 4, Anim.lerpColor(0xFFD48A12, 0xFFFFC94A, pulse));
		Draw.textCentered(g, font, text, x + 1 + tw / 2, y + 4, 0xFF3A1F00);
	}

	private static float outBack(float t) {
		float c1 = 1.70158f, c3 = c1 + 1;
		return 1 + c3 * (float) Math.pow(t - 1, 3) + c1 * (float) Math.pow(t - 1, 2);
	}
}
