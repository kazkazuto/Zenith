package dev.zenith.feature;

import com.google.gson.JsonObject;
import dev.zenith.Config;
import dev.zenith.Zenith;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Tells the Discord app you're playing, through its local connection (the same one games use for rich presence).
 * The activity is registered with this game's process id, so Discord treats the window as a running game: it shows
 * "Playing Minecraft" and offers the game for Go Live. Works whether or not Discord recognized the game by itself.
 */
public final class DiscordPresence {
	/**
	 * Discord's own Minecraft game entry, the one it shows with the game's icon and profile when it spots Minecraft by
	 * itself. Using it makes the activity the real "Minecraft" rather than an app that's only named that.
	 */
	public static final String DEFAULT_APP_ID = "356875570916753438";
	public static final String INVITE = "https://discord.gg/YWFrpePsDZ";
	public static final String LOGO = "https://raw.githubusercontent.com/kazkazuto/Zenith/main/src/main/resources/assets/zenith/icon.png";
	private static final String USING = "Using Zenith mod";
	/** The id used before, an app that was only named "Minecraft": treated as the default now. */
	private static final String OLD_APP_ID = "1578798600920633454";
	private static Link link;
	private static long started, lastTry, lastSent;
	private static String lastState = "";
	/** Discord allows a change every few seconds at most. */
	private static final long GAP = 15_000;
	private static int ticks;

	private DiscordPresence() {
	}

	public static void init() {
		started = System.currentTimeMillis() / 1000L;
		ClientTickEvents.END_CLIENT_TICK.register(mc -> tick());
		Runtime.getRuntime().addShutdownHook(new Thread(DiscordPresence::close));
	}

	private static String appId() {
		String id = Config.get().discordAppId;
		return id == null || id.isBlank() || id.trim().equals(OLD_APP_ID) ? DEFAULT_APP_ID : id.trim();
	}

	private static void tick() {
		Config c = Config.get();
		if (!c.discordPresence || appId().isEmpty()) {
			close();
			return;
		}
		if (++ticks % 20 != 0) return;
		long now = System.currentTimeMillis();
		if (link == null) {
			if (now - lastTry < 20_000) return;
			lastTry = now;
			String id = appId();
			Thread t = new Thread(() -> connect(id), "Zenith Discord");
			t.setDaemon(true);
			t.start();
			return;
		}
		if (now - lastSent < GAP) return;
		JsonObject activity = activity();
		String state = activity.toString();
		if (!state.equals(lastState) || now - lastSent > 60_000) {
			lastState = state;
			lastSent = now;
			Link l = link;
			Thread t = new Thread(() -> send(l, activity), "Zenith Discord");
			t.setDaemon(true);
			t.start();
		}
	}

	/** A line with its values filled in, cut to what Discord takes (2 to 128 characters), or "" to leave it out. */
	public static String line(String template) {
		Minecraft mc = Minecraft.getInstance();
		if (template.isBlank()) return "";
		String s = template.replace("{where}", where()).replace("{name}", mc.getUser().getName());
		// The rest are read from the game, so in the menus a line that needs them is left out.
		if (s.indexOf('{') >= 0 && mc.player == null) return "";
		s = Status.fill(mc, s).trim();
		return s.length() < 2 ? "" : s.length() > 128 ? s.substring(0, 128) : s;
	}

	/** An address for a picture choice, or null for none (or the game's own icon). */
	public static String image(String choice) {
		if (choice.equals("head"))
			return "https://mc-heads.net/avatar/" + Minecraft.getInstance().getUser().getProfileId().toString().replace("-", "") + "/256";
		return choice.startsWith("https://") && choice.length() <= 256 ? choice : null;
	}

	private static void button(com.google.gson.JsonArray into, String label, String url) {
		if (label.isBlank() || !url.startsWith("https://") || url.length() > 512) return;
		JsonObject b = new JsonObject();
		b.addProperty("label", label.length() > 32 ? label.substring(0, 32) : label);
		b.addProperty("url", url);
		into.add(b);
	}

	/** The card's two lines. With the Zenith tag on, it takes the first one that's empty. */
	public static String[] lines() {
		Config c = Config.get();
		String details = line(c.rpcLine1), state = line(c.rpcLine2);
		if (c.rpcZenith) {
			if (details.isEmpty()) details = USING;
			else if (state.isEmpty()) state = USING;
		}
		return new String[]{details, state};
	}

	/** The card's title, or "Minecraft". */
	public static String title() {
		String t = line(Config.get().rpcTitle);
		return t.isEmpty() ? "Minecraft" : t;
	}

	/** Everything Discord is told, built from the settings. */
	private static JsonObject activity() {
		Config c = Config.get();
		JsonObject activity = new JsonObject();
		if (!c.rpcTitle.isBlank() && !line(c.rpcTitle).isEmpty()) activity.addProperty("name", line(c.rpcTitle));
		String[] lines = lines();
		String details = lines[0], state = lines[1];
		if (!details.isEmpty()) activity.addProperty("details", details);
		if (!state.isEmpty()) activity.addProperty("state", state);
		if (c.rpcTimer) {
			JsonObject time = new JsonObject();
			time.addProperty("start", started);
			activity.add("timestamps", time);
		}
		JsonObject assets = new JsonObject();
		String large = image(c.rpcLargeImage), small = image(c.rpcSmallImage);
		// Discord's Minecraft entry has no uploaded pictures: leaving them out shows the game's own icon. A custom app
		// can have a "minecraft" picture of its own.
		if (large == null && c.rpcLargeImage.equals("game") && !appId().equals(DEFAULT_APP_ID)) large = "minecraft";
		String hover = line(c.rpcLargeText);
		// The Zenith logo: as the big picture in place of the game icon, else in the corner if that's free.
		if (c.rpcZenith && c.rpcLargeImage.equals("game")) {
			large = LOGO;
			if (hover.isEmpty()) hover = USING;
		} else if (c.rpcZenith && small == null) {
			small = LOGO;
			assets.addProperty("small_text", USING);
		}
		if (large != null) {
			assets.addProperty("large_image", large);
			if (!hover.isEmpty()) assets.addProperty("large_text", hover);
		}
		if (small != null) assets.addProperty("small_image", small);
		if (assets.size() > 0) activity.add("assets", assets);
		com.google.gson.JsonArray buttons = new com.google.gson.JsonArray();
		// Discord takes two buttons: Zenith's invite is one of them while it's on.
		if (c.rpcInvite) button(buttons, "Zenith Discord", INVITE);
		button(buttons, c.rpcButton1, c.rpcUrl1);
		if (!c.rpcInvite) button(buttons, c.rpcButton2, c.rpcUrl2);
		if (!buttons.isEmpty()) activity.add("buttons", buttons);
		return activity;
	}

	/** Where you are, in a few words. */
	private static String where() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return "In the menus";
		if (mc.hasSingleplayerServer()) return "Singleplayer";
		var server = mc.getCurrentServer();
		if (server != null && Config.get().discordShowServer) {
			String ip = server.ip.toLowerCase(Locale.ROOT);
			if (ip.contains("dragsim")) return "Playing on DragSim";
			return "Multiplayer";
		}
		return "Multiplayer";
	}

	private static synchronized void connect(String id) {
		if (link != null) return;
		try {
			Link l = Link.open();
			if (l == null) return;
			JsonObject hello = new JsonObject();
			hello.addProperty("v", 1);
			hello.addProperty("client_id", id);
			l.write(0, hello.toString());
			l.read(); // READY, or an error that closes the link
			link = l;
			lastState = "";
		} catch (Exception e) {
			Zenith.LOG.debug("Discord isn't reachable", e);
		}
	}

	private static synchronized void send(Link l, JsonObject activity) {
		if (l != link) return;
		try {
			JsonObject args = new JsonObject();
			args.addProperty("pid", ProcessHandle.current().pid());
			args.add("activity", activity);
			JsonObject msg = new JsonObject();
			msg.addProperty("cmd", "SET_ACTIVITY");
			msg.add("args", args);
			msg.addProperty("nonce", UUID.randomUUID().toString());
			l.write(1, msg.toString());
			// A Discord that won't take a custom title gets the rest without it.
			if (l.read().contains("\"evt\":\"ERROR\"") && activity.has("name")) {
				JsonObject plain = activity.deepCopy();
				plain.remove("name");
				args.add("activity", plain);
				l.write(1, msg.toString());
				l.read();
			}
		} catch (Exception e) {
			Zenith.LOG.debug("Lost Discord", e);
			close();
		}
	}

	public static synchronized void close() {
		if (link == null) return;
		try {
			link.close();
		} catch (Exception ignored) {
			// already gone
		}
		link = null;
	}

	/** The local connection: a named pipe on Windows, a socket file elsewhere. */
	private interface Link extends Closeable {
		void writeBytes(byte[] b) throws IOException;

		void readFully(byte[] b) throws IOException;

		default void write(int op, String json) throws IOException {
			byte[] body = json.getBytes(StandardCharsets.UTF_8);
			ByteBuffer b = ByteBuffer.allocate(8 + body.length).order(ByteOrder.LITTLE_ENDIAN);
			b.putInt(op).putInt(body.length).put(body);
			writeBytes(b.array());
		}

		default String read() throws IOException {
			byte[] head = new byte[8];
			readFully(head);
			ByteBuffer h = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN);
			int op = h.getInt(), len = h.getInt();
			if (len < 0 || len > 1 << 20) throw new IOException("bad frame");
			byte[] body = new byte[len];
			readFully(body);
			if (op == 2) throw new IOException("Discord closed: " + new String(body, StandardCharsets.UTF_8));
			return new String(body, StandardCharsets.UTF_8);
		}

		static Link open() {
			boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
			for (int i = 0; i < 10; i++) {
				try {
					if (windows) {
						RandomAccessFile f = new RandomAccessFile("\\\\.\\pipe\\discord-ipc-" + i, "rw");
						return new Link() {
							public void writeBytes(byte[] b) throws IOException {
								f.write(b);
							}

							public void readFully(byte[] b) throws IOException {
								f.readFully(b);
							}

							public void close() throws IOException {
								f.close();
							}
						};
					}
					for (Path dir : socketDirs()) {
						Path p = dir.resolve("discord-ipc-" + i);
						if (!Files.exists(p)) continue;
						SocketChannel ch = SocketChannel.open(StandardProtocolFamily.UNIX);
						ch.connect(UnixDomainSocketAddress.of(p));
						return new Link() {
							public void writeBytes(byte[] b) throws IOException {
								ByteBuffer buf = ByteBuffer.wrap(b);
								while (buf.hasRemaining()) ch.write(buf);
							}

							public void readFully(byte[] b) throws IOException {
								ByteBuffer buf = ByteBuffer.wrap(b);
								while (buf.hasRemaining()) if (ch.read(buf) < 0) throw new IOException("closed");
							}

							public void close() throws IOException {
								ch.close();
							}
						};
					}
				} catch (IOException e) {
					// try the next one
				}
			}
			return null;
		}

		private static List<Path> socketDirs() {
			List<Path> out = new ArrayList<>();
			for (String env : new String[]{"XDG_RUNTIME_DIR", "TMPDIR", "TMP", "TEMP"}) {
				String v = System.getenv(env);
				if (v != null && !v.isEmpty()) out.add(Path.of(v));
			}
			out.add(Path.of("/tmp"));
			List<Path> all = new ArrayList<>();
			for (Path d : out) {
				all.add(d);
				all.add(d.resolve("app/com.discordapp.Discord"));
				all.add(d.resolve("snap.discord"));
			}
			return all;
		}
	}
}
