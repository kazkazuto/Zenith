package dev.zenith.cape;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.zenith.Config;
import dev.zenith.Zenith;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.util.Util;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Capes: the list of them, which one each player wears, and drawing them. Your own pick is saved in the config and
 * told to the Zenith server so other Zenith users see it; theirs come back the same way.
 */
public final class Capes {
	public static final String WORKER = "https://zenith.limmyxo1.workers.dev";
	/** Tells the Zenith server which version is asking, as it can turn old ones away. */
	public static final String AGENT = "Zenith/" + dev.zenith.Changelog.VERSION;
	private static volatile String DATA = "https://raw.githubusercontent.com/kazkazuto/zenith-data/main/capes/";
	public static final int PREVIEW_ID = -4242;
	/** For recording previews: a fixed clock (ms) for the menu preview's cape instead of the real one (-1 for real time). */
	public static long previewClock = -1;

	static long now(int id) {
		return id == PREVIEW_ID && previewClock >= 0 ? previewClock : Util.getMillis();
	}
	/** The capes that come inside the mod. */
	private static final java.util.Set<String> BUNDLED = java.util.Set.of("ocean", "aurora", "lava", "prism", "galaxy", "sakura", "ember", "matrix");

	/** One cape in the list. {@code variantOf} is set on variants (Centre/Upright), which show as chips under their cape. */
	public record Entry(String id, String name, String blurb, boolean special, String file, String variantOf, String variantLabel, boolean exclusive, String unlock) {
		public Entry(String id, String name, String blurb, boolean special, String file, String variantOf, String variantLabel, boolean exclusive) {
			this(id, name, blurb, special, file, variantOf, variantLabel, exclusive, null);
		}
	}

	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();
	private static final Map<String, CapeSource> SOURCES = new ConcurrentHashMap<>();
	private static final Map<String, Boolean> LOADING = new ConcurrentHashMap<>();
	private static final Map<String, CapeTexture> TEXTURES = new HashMap<>();
	private static final Map<String, String> OTHERS = new ConcurrentHashMap<>();
	private static volatile List<Entry> catalog = builtIn();
	private static long lastPublishTry;
	private static final dev.zenith.share.Backoff RETRY = new dev.zenith.share.Backoff();
	private static volatile String status = "";

	private Capes() {
	}

	// ------------------------------------------------------------------ the list

	private static List<Entry> builtIn() {
		List<Entry> l = new ArrayList<>();
		l.add(new Entry("polaris", "Polaris", "Zenith's star in motion", false, null, null, null, false));
		l.add(new Entry("ocean", "Ocean Waves", "Hokusai's wave, rolling", false, null, null, null, false));
		l.add(new Entry("aurora", "Aurora", "Northern lights", false, null, null, null, false));
		l.add(new Entry("lava", "Lava", "Slow molten flow", false, null, null, null, false));
		l.add(new Entry("prism", "Prism", "Shifting spectrum", false, null, null, null, false));
		l.add(new Entry("galaxy", "Galaxy", "Spiral and stars", false, null, null, null, false));
		l.add(new Entry("sakura", "Sakura", "Falling petals", false, null, null, null, false));
		l.add(new Entry("ember", "Ember", "Rising sparks", false, null, null, null, false));
		l.add(new Entry("matrix", "Matrix", "Falling code", false, null, null, null, false));
		l.add(new Entry("armor", "Armor match", "Your chestplate's color", false, null, null, null, false));
		l.add(new Entry("armorfull", "Armor set", "Chestplate to boots, blended", false, null, null, null, false));
		return l;
	}

	public static List<Entry> all() {
		return catalog;
	}

	public static List<Entry> zenithCapes() {
		return catalog.stream().filter(e -> !e.special() && e.variantOf() == null && e.unlock() == null).toList();
	}

	public static List<Entry> specialCapes() {
		return catalog.stream().filter(e -> e.special() && e.variantOf() == null && e.unlock() == null).toList();
	}

	/** Capes you earn (a collectible set unlocks them): for the Collectibles page. */
	public static List<Entry> collectibleCapes(String unlock) {
		return catalog.stream().filter(e -> unlock.equals(e.unlock()) && e.variantOf() == null).toList();
	}

	public static List<Entry> variantsOf(String id) {
		return catalog.stream().filter(e -> id.equals(e.variantOf())).toList();
	}

	public static Entry find(String id) {
		if (LunarCapes.is(id)) {
			LunarCapes.Cloak l = LunarCapes.find(id);
			return l == null ? null : new Entry(l.id(), l.name(), l.category() + (l.animated() ? ", moves" : ""), false, null, null, null, false);
		}
		for (Entry e : catalog) if (e.id().equals(id)) return e;
		return null;
	}

	/** The base cape an id belongs to (a variant's own cape), for highlighting the right card. */
	public static String baseOf(String id) {
		Entry e = find(id);
		return e != null && e.variantOf() != null ? e.variantOf() : id;
	}

	public static String mine() {
		String id = Config.get().capeId;
		return id == null || id.isBlank() ? null : id;
	}

	public static String status() {
		return status;
	}

	// ------------------------------------------------------------------ setup

	public static void init() {
		LunarCapes.init();
		Thread t = new Thread(Capes::loadCatalog, "Zenith cape list");
		t.setDaemon(true);
		t.start();
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(Capes::tick);
		net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> OTHERS.clear());
	}

	/** Loads the cape list (and its files) from somewhere else, for testing new capes before they go live. */
	public static void useData(String base) {
		DATA = base.endsWith("/") ? base : base + "/";
		SOURCES.keySet().removeIf(k -> !k.equals("polaris") && !BUNDLED.contains(k) && !k.startsWith("armor"));
		LOADING.clear();
		loadCatalog();
	}

	private static void loadCatalog() {
		try {
			HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(DATA + "catalog.json")).timeout(Duration.ofSeconds(10)).header("User-Agent", "Zenith").GET().build(),
					HttpResponse.BodyHandlers.ofString());
			if (r.statusCode() != 200) return;
			JsonArray arr = JsonParser.parseString(r.body()).getAsJsonObject().getAsJsonArray("capes");
			List<Entry> l = builtIn();
			for (JsonElement el : arr) {
				JsonObject o = el.getAsJsonObject();
				String id = str(o, "id");
				if (id.isEmpty() || find(id) != null && l.stream().anyMatch(e -> e.id().equals(id))) continue;
				boolean special = !"zenith".equals(str(o, "group"));
				l.add(new Entry(id, str(o, "name").isEmpty() ? id : str(o, "name"), str(o, "blurb"), special,
						!str(o, "hdFile").isEmpty() ? str(o, "hdFile") : str(o, "file").isEmpty() ? id + ".zcape" : str(o, "file"),
						str(o, "variantOf").isEmpty() ? null : str(o, "variantOf"), str(o, "variantLabel"),
						o.has("exclusive") && o.get("exclusive").getAsBoolean(), str(o, "unlock").isEmpty() ? null : str(o, "unlock")));
			}
			catalog = List.copyOf(l);
		} catch (Exception e) {
			Zenith.LOG.debug("Cape list unavailable", e);
		}
	}

	private static String str(JsonObject o, String k) {
		return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
	}

	// ------------------------------------------------------------------ the picture for a cape id

	/** The pictures for an id, or null while they're still loading (or if they can't be). Armour capes need the wearer's pieces. */
	static CapeSource source(String id, AvatarRenderState state) {
		if ("local_event_horizon".equals(id)) return HorizonCape.get();
		if (LunarCapes.is(id)) return LunarCapes.source(id);
		if (id.equals("armor") || id.equals("armorfull")) {
			if (state == null) return ArmorSource.of(new ItemStack(net.minecraft.world.item.Items.DIAMOND_CHESTPLATE), new ItemStack(net.minecraft.world.item.Items.GOLDEN_LEGGINGS), new ItemStack(net.minecraft.world.item.Items.NETHERITE_BOOTS), id.equals("armorfull"));
			ArmorSource a = ArmorSource.of(state.chestEquipment, state.legsEquipment, state.feetEquipment, id.equals("armorfull"));
			if (a == null) return null;
			return SOURCES.computeIfAbsent("armor:" + a.key, k -> a);
		}
		CapeSource s = SOURCES.get(id);
		if (s != null) return s;
		if (LOADING.putIfAbsent(id, true) == null) {
			Thread t = new Thread(() -> loadFile(id), "Zenith cape " + id);
			t.setDaemon(true);
			t.start();
		}
		return null;
	}

	private static void loadFile(String id) {
		try {
			if (id.equals("polaris")) {
				SOURCES.put(id, new PolarisSource());
				return;
			}
			byte[] bytes;
			Entry e = find(id);
			{
				// The built-in capes live in zenith-data too (they made the jar 8 MB): downloaded once, then kept.
				String file = BUNDLED.contains(id) ? id + ".zcape" : e == null ? null : e.file();
				if (file == null) return;
				Path dir = FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("capes");
				Files.createDirectories(dir);
				Path cached = dir.resolve(file.replaceAll("[^A-Za-z0-9._-]", "_"));
				if (Files.isRegularFile(cached)) bytes = Files.readAllBytes(cached);
				else {
					HttpResponse<byte[]> r = HTTP.send(HttpRequest.newBuilder(URI.create(DATA + file)).timeout(Duration.ofSeconds(30)).header("User-Agent", "Zenith").GET().build(),
							HttpResponse.BodyHandlers.ofByteArray());
					if (r.statusCode() != 200) throw new java.io.IOException("HTTP " + r.statusCode());
					bytes = r.body();
					Files.write(cached, bytes);
				}
			}
			SOURCES.put(id, ZipSource.read(bytes));
		} catch (Exception ex) {
			Zenith.LOG.debug("Couldn't load cape {}", id, ex);
			// Try again later rather than never.
			new Thread(() -> {
				try {
					Thread.sleep(60_000);
				} catch (InterruptedException ignored) {
				}
				LOADING.remove(id);
			}).start();
		}
	}

	// ------------------------------------------------------------------ who wears what

	/** The cape id a rendered player wears, or null for none. */
	private static String idFor(AvatarRenderState state) {
		if (state.id == PREVIEW_ID) return previewId;
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return null;
		Entity e = mc.level.getEntity(state.id);
		if (!(e instanceof Player p)) return null;
		if (mc.player != null && p.getUUID().equals(mc.player.getUUID()))
			return dev.zenith.feature.price.Achievements.wearing(dev.zenith.feature.price.Achievements.Reward.CAPE) ? "local_event_horizon" : mine();
		if (!Config.get().seeOtherCapes) return null;
		return OTHERS.get(p.getUUID().toString().replace("-", ""));
	}

	private static String previewId;

	/** Sets what the menu's live preview shows. */
	public static void preview(String id) {
		previewId = id;
	}

	// ------------------------------------------------------------------ drawing

	/** Draws a Zenith cape for this player in place of the game's. Returns false to let the game draw its own. */
	public static boolean submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state) {
		if (state.isInvisible || !state.showCape && state.id != PREVIEW_ID) return false;
		String id = idFor(state);
		if (id == null) return false;
		if (state.chestEquipment != null && BuiltInRegistries.ITEM.getKey(state.chestEquipment.getItem()).getPath().contains("elytra")) return false;
		CapeSource source = source(id, state);
		if (source == null) return false;
		Config c = Config.get();
		boolean longShape = state.id == PREVIEW_ID ? previewLong : (isMe(state) ? c.capeLong : sharedLong);
		// A Lunar cloak's art is the classic shape; stretched over the long one it would look wrong.
		if (LunarCapes.is(id)) longShape = false;
		float length = state.id == PREVIEW_ID || isMe(state) ? lengthFor(longShape) / 100f : 1f;
		boolean physics = state.id == PREVIEW_ID ? previewPhysics : (isMe(state) ? c.capePhysics : true);
		String key = id + (source instanceof ArmorSource a ? ":" + a.key : "") + (longShape ? ":L" : ":C") + source.width()
				+ (!c.capeOthersAnimate && state.id != PREVIEW_ID && !isMe(state) ? ":still" : "");
		CapeTexture tex = TEXTURES.get(key);
		if (tex == null) {
			tex = new CapeTexture(longShape, source.width(), source.heightOf(longShape));
			TEXTURES.put(key, tex);
		}
		boolean frozen = !c.capeOthersAnimate && state.id != PREVIEW_ID && !isMe(state);
		tex.update(source, longShape, frozen ? 0 : now(state.id));

		pose.pushPose();
		boolean armoured = state.chestEquipment != null && !state.chestEquipment.isEmpty();
		if (armoured) pose.translate(0f, -0.053125f, 0.06875f);
		ZenithCapeModel.get().submit(pose, collector, state, RenderTypes.entityCutout(tex.id), light, longShape, length, physics, LunarCapes.is(id));
		pose.popPose();
		return true;
	}

	/** The length setting, in percent, for a shape: Classic and Long flowing each have their own. */
	public static int lengthFor(boolean longShape) {
		Config c = Config.get();
		return longShape ? c.capeLengthPctLong : c.capeLengthPct;
	}

	public static boolean previewLong, previewPhysics = true;
	private static final boolean sharedLong = false;

	private static boolean isMe(AvatarRenderState state) {
		Minecraft mc = Minecraft.getInstance();
		return mc.player != null && state.id == mc.player.getId();
	}

	// ------------------------------------------------------------------ talking to the Zenith server

	private static void tick(Minecraft mc) {
		long now = System.currentTimeMillis();
		if (!TEXTURES.isEmpty() && now % 20 == 0) {
			TEXTURES.values().removeIf(t -> {
				if (net.minecraft.util.Util.getMillis() - t.lastUsed > 30_000) {
					t.close();
					return true;
				}
				return false;
			});
		}
		if (mc.player == null) return;
		String mineNow = mine() == null ? "" : mine();
		if (!mineNow.equals(dev.zenith.share.Sent.get("cape")) && RETRY.ready() && now - lastPublishTry > 15_000) {
			lastPublishTry = now;
			async("Zenith cape publish", () -> publish(mineNow, null));
		}
	}

	private static void async(String name, Runnable r) {
		Thread t = new Thread(r, name);
		t.setDaemon(true);
		t.start();
	}

	/** Everyone's capes, from the shared fetch. */
	public static void apply(JsonObject o) {
		if (o == null) return;
		Map<String, String> fresh = new HashMap<>();
		for (String k : o.keySet()) {
			JsonObject v = o.getAsJsonObject(k);
			if (v.has("cape")) fresh.put(k, v.get("cape").getAsString());
		}
		OTHERS.clear();
		OTHERS.putAll(fresh);
	}

	/** Tells the server which cape {@code username} (you, or for staff another player) wears. Proves it's you through Mojang. */
	public static String publish(String cape, String target) {
		String stage = "asking the Zenith server for a code";
		try {
			Minecraft mc = Minecraft.getInstance();
			var user = mc.getUser();
			HttpResponse<String> n = HTTP.send(HttpRequest.newBuilder(URI.create(WORKER + "/nonce")).timeout(Duration.ofSeconds(10)).header("User-Agent", AGENT).GET().build(),
					HttpResponse.BodyHandlers.ofString());
			if (n.statusCode() != 200) return fail(stage, "the server answered " + n.statusCode() + brief(n.body()));
			String serverId;
			try {
				serverId = JsonParser.parseString(n.body()).getAsJsonObject().get("serverId").getAsString();
			} catch (Exception e) {
				return fail(stage, "the server's reply wasn't a code" + brief(n.body()));
			}
			stage = "proving your account to Mojang's session server";
			mc.services().sessionService().joinServer(user.getProfileId(), user.getAccessToken(), dev.zenith.core.SignInCode.check(serverId));
			stage = "sending your cape to the Zenith server";
			JsonObject body = new JsonObject();
			body.addProperty("username", user.getName());
			body.addProperty("serverId", serverId);
			body.addProperty("cape", cape);
			if (target != null) body.addProperty("target", target);
			HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(WORKER + "/cape")).timeout(Duration.ofSeconds(15)).header("User-Agent", AGENT)
					.header("content-type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString())).build(), HttpResponse.BodyHandlers.ofString());
			if (r.statusCode() == 200) {
				if (target == null) dev.zenith.share.Sent.put("cape", cape);
				RETRY.worked();
				status = "";
				return "ok";
			}
			String msg = "";
			try {
				msg = JsonParser.parseString(r.body()).getAsJsonObject().get("error").getAsString();
			} catch (Exception ignored) {
			}
			return fail(stage, "the server answered " + r.statusCode() + (msg.isEmpty() ? brief(r.body()) : " (" + msg + ")"));
		} catch (java.net.http.HttpTimeoutException e) {
			return fail(stage, "it timed out, so the Zenith server or your connection is slow right now");
		} catch (java.net.ConnectException | java.nio.channels.UnresolvedAddressException e) {
			return fail(stage, "couldn't connect (" + e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage()) + "), so your internet or a firewall is blocking it");
		} catch (javax.net.ssl.SSLException e) {
			return fail(stage, "a secure connection couldn't be made (" + e.getMessage() + "), often an antivirus or VPN");
		} catch (Exception e) {
			Zenith.LOG.warn("Cape sharing failed while {}", stage, e);
			return fail(stage, e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage()));
		}
	}

	private static String brief(String body) {
		if (body == null) return "";
		String s = body.replaceAll("\\s+", " ").trim();
		if (s.isEmpty()) return "";
		return ": " + (s.length() > 80 ? s.substring(0, 80) + "…" : s);
	}

	private static String fail(String stage, String why) {
		RETRY.failed();
		status = "it failed while " + stage + " — " + why;
		Zenith.LOG.warn("Cape sharing: {}", status);
		return status;
	}

	/** Tries to share your cape again right away, instead of waiting for the next automatic try. */
	public static void retryNow() {
		String now = mine() == null ? "" : mine();
		lastPublishTry = System.currentTimeMillis();
		status = "trying…";
		async("Zenith cape publish", () -> publish(now, null));
	}

	/** Staff: give another player a cape (runs in the background). */
	public static void give(String player, String cape, java.util.function.Consumer<String> done) {
		async("Zenith cape give", () -> done.accept(publish(cape, player)));
	}
}
