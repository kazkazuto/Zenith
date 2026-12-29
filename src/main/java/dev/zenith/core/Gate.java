package dev.zenith.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.tree.CommandNode;
import dev.zenith.Changelog;
import dev.zenith.Zenith;
import dev.zenith.cape.Capes;
import dev.zenith.ui.LockScreen;
import dev.zenith.update.Updater;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.time.Duration;
import java.util.Base64;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;

/**
 * Whether Zenith may run: the owner can turn off old versions and blacklist players. The rules come from the Zenith
 * server, but only count with the owner's signature. The last ones are kept, so being offline changes nothing.
 */
public final class Gate {
	public enum Why { OPEN, PLAYER, VERSION }

	record Rules(long number, String min, Set<String> off, Set<String> players) {
	}

	private static final String OWNER_KEY = "MCowBQYDK2VwAyEA63UlO1+bE6jeWpRvp23jfKXOD5WzI9i6I8t8qPjnv8w=";
	private static final long EVERY = 5 * 60_000;
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("rules.json");
	private static volatile Rules rules = new Rules(0, "", Set.of(), Set.of());
	private static volatile Why why = Why.OPEN;
	private static volatile boolean busy;
	private static long next;
	private static Object toldIn;

	private Gate() {
	}

	public static boolean locked() {
		return why != Why.OPEN;
	}

	public static Why why() {
		return why;
	}

	/** Before anything else starts, so a locked Zenith never gets going. */
	public static void init() {
		try {
			if (Files.exists(FILE)) take(read(Files.readString(FILE), ownerKey()));
		} catch (Exception e) {
			Zenith.LOG.warn("Couldn't read the saved Zenith rules", e);
		}
		ClientTickEvents.END_CLIENT_TICK.register(Gate::tick);
	}

	private static void tick(Minecraft mc) {
		long now = System.currentTimeMillis();
		if (now >= next && !busy && !FabricLoader.getInstance().isDevelopmentEnvironment()) {
			next = now + EVERY;
			busy = true;
			Thread t = new Thread(Gate::fetch, "Zenith rules");
			t.setDaemon(true);
			t.start();
		}
		if (!locked()) return;
		if (mc.screen != null && mc.screen.getClass().getName().startsWith("dev.zenith.") && !(mc.screen instanceof LockScreen)) mc.setScreen(new LockScreen());
		if (mc.player == null) toldIn = null;
		else if (toldIn != mc.getConnection()) {
			toldIn = mc.getConnection();
			tell();
		}
	}

	public static void tell() {
		if (why == Why.PLAYER) Say.say("§cYou're blacklisted from Zenith, so none of it works for you.");
		else if (why == Why.VERSION) Say.say("§cZenith " + Changelog.VERSION + " no longer works. §7Type §f/z update§7 to get the newest version.");
	}

	private static void fetch() {
		try {
			HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(Capes.WORKER + "/rules")).timeout(Duration.ofSeconds(10))
					.header("User-Agent", Capes.AGENT).GET().build(), HttpResponse.BodyHandlers.ofString());
			if (r.statusCode() != 200) return;
			Rules got = read(r.body(), ownerKey());
			if (got == null || got.number <= rules.number) return;
			Files.createDirectories(FILE.getParent());
			Path part = FILE.resolveSibling("rules.json.tmp");
			Files.writeString(part, r.body());
			Files.move(part, FILE, StandardCopyOption.REPLACE_EXISTING);
			Minecraft.getInstance().execute(() -> take(got));
		} catch (Exception e) {
			Zenith.LOG.debug("Couldn't check the Zenith rules", e);
		} finally {
			busy = false;
		}
	}

	private static PublicKey ownerKey() throws Exception {
		return key(OWNER_KEY);
	}

	static PublicKey key(String base64) throws Exception {
		return KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(base64)));
	}

	/** The rules in a reply, or null when there are none or the owner didn't sign them. */
	static Rules read(String body, PublicKey owner) throws Exception {
		JsonObject o = JsonParser.parseString(body).getAsJsonObject();
		if (!o.has("rules") || !o.has("signature")) return null;
		String text = o.get("rules").getAsString();
		Signature check = Signature.getInstance("Ed25519");
		check.initVerify(owner);
		check.update(text.getBytes(StandardCharsets.UTF_8));
		if (!check.verify(Base64.getDecoder().decode(o.get("signature").getAsString()))) return null;
		JsonObject r = JsonParser.parseString(text).getAsJsonObject();
		return new Rules(r.get("number").getAsLong(), r.get("min").getAsString(), all(r, "off"), all(r, "players"));
	}

	private static Set<String> all(JsonObject o, String name) {
		Set<String> out = new HashSet<>();
		for (JsonElement e : o.getAsJsonArray(name)) out.add(e.getAsString());
		return out;
	}

	static void take(Rules r) {
		if (r == null) return;
		rules = r;
		Why now = judge(r, Changelog.VERSION, Minecraft.getInstance().getUser().getProfileId());
		if (now == why) return;
		// What was switched off comes back first, so nothing stays off by mistake.
		DragSimOnly.release();
		why = now;
		toldIn = null;
		if (why == Why.VERSION) Updater.check();
		DragSimOnly.refresh();
	}

	static Why judge(Rules r, String version, UUID player) {
		if (!Owner.ME.equals(player) && r.players.contains(hash(player))) return Why.PLAYER;
		return !r.min.isEmpty() && Updater.newer(version, r.min) < 0 || r.off.contains(version) ? Why.VERSION : Why.OPEN;
	}

	/** The public list holds no UUIDs, only these. tools/OwnerRules.java and worker.js make them the same way. */
	static String hash(UUID id) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(("zenith:" + id.toString().replace("-", "")).getBytes(StandardCharsets.UTF_8)));
		} catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	/** Puts the check in front of each of Zenith's commands. Updating stays possible. */
	@SuppressWarnings({"rawtypes", "unchecked"})
	public static void guard(CommandNode node) {
		if (node.getName().equals("update")) return;
		Command run = node.getCommand();
		if (run != null) try {
			var field = CommandNode.class.getDeclaredField("command");
			field.setAccessible(true);
			field.set(node, (Command) c -> {
				if (!locked()) return run.run(c);
				tell();
				return 0;
			});
		} catch (ReflectiveOperationException e) {
			Zenith.LOG.warn("Couldn't guard a command", e);
		}
		for (Object child : node.getChildren()) guard((CommandNode) child);
	}
}
