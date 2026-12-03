package dev.zenith.feature;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import dev.zenith.Zenith;
import dev.zenith.ui.Draw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Semaphore;

/**
 * Players' faces from their skins, for the friends list. Someone online uses the skin the game already has;
 * anyone else's is looked up by name with Mojang and kept in .minecraft/zenith/cache/heads for three days.
 */
public final class Heads {
	private static final Map<String, Identifier> LOADED = new HashMap<>();
	private static final Map<String, Boolean> ASKED = new HashMap<>();
	private static final Semaphore AT_ONCE = new Semaphore(3);
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();
	private static final long KEEP_MS = 3L * 24 * 60 * 60 * 1000;
	private static int textures;

	private Heads() {
	}

	private static Path cache() {
		return Minecraft.getInstance().gameDirectory.toPath().resolve("zenith").resolve("cache").resolve("heads");
	}

	/** The skin texture to draw a face from, or null while it's still on its way. */
	public static Identifier skin(String name) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.getConnection() != null) {
			PlayerInfo info = mc.getConnection().getPlayerInfo(name);
			if (info != null) return info.getSkin().body().texturePath();
		}
		String key = name.toLowerCase(Locale.ROOT);
		Identifier have = LOADED.get(key);
		if (have != null || ASKED.containsKey(key)) return have;
		ASKED.put(key, true);
		CompletableFuture.runAsync(() -> fetch(key));
		return null;
	}

	private static void fetch(String key) {
		try {
			Path file = cache().resolve(key + ".png");
			byte[] png = null;
			if (Files.exists(file) && System.currentTimeMillis() - Files.getLastModifiedTime(file).toMillis() < KEEP_MS) {
				png = Files.readAllBytes(file);
			} else {
				AT_ONCE.acquire();
				try {
					png = download(key);
				} finally {
					AT_ONCE.release();
				}
				if (png != null) {
					Files.createDirectories(cache());
					Files.write(file, png);
				} else if (Files.exists(file)) {
					png = Files.readAllBytes(file); // an old copy beats none
				}
			}
			if (png == null) return;
			byte[] bytes = png;
			Minecraft.getInstance().execute(() -> {
				try {
					NativeImage image = NativeImage.read(bytes);
					Identifier id = Identifier.fromNamespaceAndPath(Zenith.ID, "head/" + textures++);
					Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "Zenith head " + key, image));
					LOADED.put(key, id);
				} catch (Exception e) {
					Zenith.LOG.debug("Couldn't read the skin of {}", key, e);
				}
			});
		} catch (Exception e) {
			Zenith.LOG.debug("Couldn't get the skin of {}", key, e);
		}
	}

	/** Name to UUID to skin address to skin, with Mojang. Null if any step fails (no such account, say). */
	private static byte[] download(String name) throws Exception {
		HttpResponse<String> who = HTTP.send(get("https://api.mojang.com/users/profiles/minecraft/" + name), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		if (who.statusCode() != 200) return null;
		String id = JsonParser.parseString(who.body()).getAsJsonObject().get("id").getAsString();
		HttpResponse<String> profile = HTTP.send(get("https://sessionserver.mojang.com/session/minecraft/profile/" + id), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		if (profile.statusCode() != 200) return null;
		for (var p : JsonParser.parseString(profile.body()).getAsJsonObject().getAsJsonArray("properties")) {
			JsonObject prop = p.getAsJsonObject();
			if (!"textures".equals(prop.get("name").getAsString())) continue;
			String json = new String(Base64.getDecoder().decode(prop.get("value").getAsString()), StandardCharsets.UTF_8);
			JsonObject tex = JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("textures");
			if (tex == null || !tex.has("SKIN")) return null;
			String url = tex.getAsJsonObject("SKIN").get("url").getAsString().replace("http://", "https://");
			HttpResponse<byte[]> skin = HTTP.send(get(url), HttpResponse.BodyHandlers.ofByteArray());
			return skin.statusCode() == 200 && skin.body().length < 200_000 ? skin.body() : null;
		}
		return null;
	}

	private static HttpRequest get(String url) {
		return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10)).header("User-Agent", "Zenith").GET().build();
	}

	/** Draws a face (with its hat layer) {@code size} pixels square; a lettered tile while the skin loads. */
	public static void draw(GuiGraphicsExtractor g, String name, int x, int y, int size, int fallback) {
		Identifier skin = skin(name);
		if (skin == null) {
			Draw.round(g, x, y, size, size, Math.max(2, size / 6), fallback);
			Draw.textCentered(g, Minecraft.getInstance().font, name.substring(0, Math.min(2, name.length())), x + size / 2, y + size / 2 - 4, 0xFFFFFFFF);
			return;
		}
		g.blit(RenderPipelines.GUI_TEXTURED, skin, x, y, 8, 8, size, size, 8, 8, 64, 64);
		g.blit(RenderPipelines.GUI_TEXTURED, skin, x, y, 40, 8, size, size, 8, 8, 64, 64);
	}
}
