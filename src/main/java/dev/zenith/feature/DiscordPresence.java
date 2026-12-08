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
	/** The id used before, an app that was only named "Minecraft": treated as the default now. */
	private static final String OLD_APP_ID = "1578798600920633454";
	private static Link link;
	private static long started, lastTry, lastSent;
	private static String lastState = "";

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
		long now = System.currentTimeMillis();
		String state = state();
		if (link == null) {
			if (now - lastTry < 20_000) return;
			lastTry = now;
			String id = appId();
			Thread t = new Thread(() -> connect(id), "Zenith Discord");
			t.setDaemon(true);
			t.start();
			return;
		}
		if (!state.equals(lastState) || now - lastSent > 60_000) {
			lastState = state;
			lastSent = now;
			Link l = link;
			Thread t = new Thread(() -> send(l, state), "Zenith Discord");
			t.setDaemon(true);
			t.start();
		}
	}

	/** A short line under "Minecraft": where you are. */
	private static String state() {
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

	private static synchronized void send(Link l, String state) {
		if (l != link) return;
		try {
			JsonObject time = new JsonObject();
			time.addProperty("start", started);
			JsonObject activity = new JsonObject();
			activity.addProperty("state", state);
			activity.add("timestamps", time);
			// Discord's Minecraft entry has no uploaded pictures: leaving them out shows the game's own icon. A custom app
			// can have a "minecraft" picture of its own.
			if (!appId().equals(DEFAULT_APP_ID)) {
				JsonObject assets = new JsonObject();
				assets.addProperty("large_image", "minecraft");
				assets.addProperty("large_text", "Minecraft: Java Edition");
				activity.add("assets", assets);
			}
			JsonObject args = new JsonObject();
			args.addProperty("pid", ProcessHandle.current().pid());
			args.add("activity", activity);
			JsonObject msg = new JsonObject();
			msg.addProperty("cmd", "SET_ACTIVITY");
			msg.add("args", args);
			msg.addProperty("nonce", UUID.randomUUID().toString());
			l.write(1, msg.toString());
			l.read();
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
