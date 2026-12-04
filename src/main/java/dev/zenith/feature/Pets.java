package dev.zenith.feature;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.ui.Draw;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EnderDragonRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * A pet that floats beside you and follows you about, drawn only on your screen: a baby cat, a wolf puppy, a tiny
 * ender dragon, or your own skin (a mini player) or picture. Skins and pictures come from .minecraft/zenith/pets and
 * from the shared list next to the custom names (pets.json in zenith-data), which everyone with Zenith gets.
 * <p>
 * Nothing is added to the world: the pet is worked out each tick, then drawn over the game where it would be,
 * using the same entity drawing the inventory uses for your player.
 */
public final class Pets {
	/** A custom skin or picture to pick from: where it came from, its name, and its texture once loaded. */
	public static final class Choice {
		public final String key, name;
		final boolean shared;
		boolean skin, slim;
		Identifier texture;
		int width, height;

		Choice(String key, String name, boolean shared) {
			this.key = key;
			this.name = name;
			this.shared = shared;
		}
	}

	public static final String SHARED_URL = "https://raw.githubusercontent.com/kazkazuto/zenith-data/main/pets.json";

	private static final List<Choice> CHOICES = new ArrayList<>();
	private static final List<Choice> SHARED = new ArrayList<>();
	private static String sharedStatus = "the shared list (not loaded yet)";
	private static int textures;

	/** Where the pet is, was last tick, and which way it faces. */
	private static Vec3 pos, prevPos;
	private static float yaw, prevYaw, walk, walkSpeed;
	private static Entity entity;
	private static Config.PetKind entityKind;
	private static Level entityLevel;

	private Pets() {
	}

	public static void init() {
		reload();
	}

	// ------------------------------------------------------------------ the choices

	public static Path folder() {
		return Minecraft.getInstance().gameDirectory.toPath().resolve("zenith").resolve("pets");
	}

	/** A custom pet by its key, or null. */
	public static Choice find(String key) {
		for (Choice c : CHOICES) if (c.key.equals(key)) return c;
		return null;
	}

	public static List<Choice> choices() {
		return CHOICES;
	}

	public static String sharedStatus() {
		return sharedStatus;
	}

	/** Looks in the pets folder again and fetches the shared list again. */
	public static void reload() {
		Minecraft mc = Minecraft.getInstance();
		CHOICES.removeIf(c -> !c.shared);
		try {
			Files.createDirectories(folder());
			try (Stream<Path> files = Files.list(folder())) {
				for (Path p : files.sorted().toList()) {
					String file = p.getFileName().toString();
					if (!file.toLowerCase(Locale.ROOT).endsWith(".png")) continue;
					Choice c = new Choice("local:" + file, file.substring(0, file.length() - 4), false);
					try (InputStream in = Files.newInputStream(p)) {
						load(c, NativeImage.read(in), null);
						CHOICES.add(c);
					} catch (Exception e) {
						Zenith.LOG.warn("Couldn't load pet picture {}", p, e);
					}
				}
			}
		} catch (Exception e) {
			Zenith.LOG.warn("Couldn't read the pets folder", e);
		}
		fetchShared(mc);
	}

	/** Turns a PNG into a texture: a 64×64 or 64×32 image is a skin, anything else a picture. */
	private static void load(Choice c, NativeImage image, String arms) {
		c.width = image.getWidth();
		c.height = image.getHeight();
		c.skin = c.width == 64 && (c.height == 64 || c.height == 32);
		c.slim = arms != null ? arms.equalsIgnoreCase("slim") : c.skin && c.height == 64 && slimArms(image);
		c.texture = Identifier.fromNamespaceAndPath(Zenith.ID, "pet/" + textures++);
		Minecraft.getInstance().getTextureManager().register(c.texture, new DynamicTexture(() -> "Zenith pet " + c.name, image));
	}

	/** Slim ("Alex") skins leave the last two columns of the right arm see-through. */
	private static boolean slimArms(NativeImage image) {
		for (int x = 54; x <= 55; x++) {
			for (int y = 20; y < 32; y++) if ((image.getPixel(x, y) >>> 24) != 0) return false;
		}
		return true;
	}

	/**
	 * The shared pets: pets.json next to the custom names, like
	 * {"pets": [{"name": "Star", "file": "pets/star.png", "arms": "slim"}]}, with each file beside it.
	 */
	private static void fetchShared(Minecraft mc) {
		sharedStatus = "the shared list (loading…)";
		HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();
		HttpRequest request = HttpRequest.newBuilder(URI.create(SHARED_URL)).timeout(Duration.ofSeconds(10)).header("User-Agent", "Zenith").GET().build();
		client.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)).whenComplete((response, error) -> {
			if (error != null || response.statusCode() != 200) {
				sharedStatus = response != null && response.statusCode() == 404 ? "no shared pets yet" : "the shared list (couldn't reach it)";
				return;
			}
			try {
				JsonObject root = JsonParser.parseString(response.body()).getAsJsonObject();
				String base = SHARED_URL.substring(0, SHARED_URL.lastIndexOf('/') + 1);
				List<Object[]> wanted = new ArrayList<>();
				if (root.has("pets")) {
					for (JsonElement el : root.getAsJsonArray("pets")) {
						JsonObject o = el.getAsJsonObject();
						if (!o.has("file")) continue;
						String file = o.get("file").getAsString();
						if (file.contains("..") || file.startsWith("/") || !file.toLowerCase(Locale.ROOT).endsWith(".png")) continue;
						String name = o.has("name") ? o.get("name").getAsString() : file;
						String arms = o.has("arms") ? o.get("arms").getAsString() : null;
						wanted.add(new Object[]{name, base + file, arms});
					}
				}
				sharedStatus = wanted.size() + " shared pet" + (wanted.size() == 1 ? "" : "s");
				for (Object[] w : wanted) {
					HttpRequest img = HttpRequest.newBuilder(URI.create((String) w[1])).timeout(Duration.ofSeconds(15)).header("User-Agent", "Zenith").GET().build();
					client.sendAsync(img, HttpResponse.BodyHandlers.ofByteArray()).thenAccept(r -> {
						if (r.statusCode() != 200 || r.body().length > 4_000_000) return;
						mc.execute(() -> {
							try {
								Choice c = new Choice("shared:" + w[1], (String) w[0], true);
								load(c, NativeImage.read(r.body()), (String) w[2]);
								CHOICES.removeIf(old -> old.key.equals(c.key));
								CHOICES.add(c);
							} catch (Exception e) {
								Zenith.LOG.warn("Couldn't load shared pet {}", w[1], e);
							}
						});
					});
				}
			} catch (Exception e) {
				sharedStatus = "the shared list (couldn't read it)";
				Zenith.LOG.warn("Couldn't read the shared pets list", e);
			}
		});
	}

	private static Choice current() {
		String key = Config.get().petImage;
		for (Choice c : CHOICES) if (c.key.equals(key)) return c;
		return CHOICES.isEmpty() ? null : CHOICES.getFirst();
	}

	public static String currentName() {
		Choice c = current();
		return c == null ? "None" : c.name + (c.shared ? " (shared)" : "");
	}

	public static void cycle(int step) {
		if (CHOICES.isEmpty()) return;
		Choice c = current();
		int i = c == null ? 0 : CHOICES.indexOf(c);
		Config.get().petImage = CHOICES.get(Math.floorMod(i + step, CHOICES.size())).key;
	}

	public static void openFolder() {
		try {
			Files.createDirectories(folder());
		} catch (Exception ignored) {
		}
		Util.getPlatform().openPath(folder());
	}

	/** What the array list shows after "Pet". */
	public static String label() {
		Config c = Config.get();
		if (!c.petName.isBlank()) return c.petName.trim();
		return switch (c.pet) {
			case CAT -> "Cat";
			case DOG -> "Dog";
			case DRAGON -> "Dragon";
			case CUSTOM -> current() == null ? "Custom" : current().name;
		};
	}

	// ------------------------------------------------------------------ following you

	public static void tick(Minecraft mc) {
		Config c = Config.get();
		if (!c.petEnabled || mc.player == null || mc.level == null) {
			pos = null;
			return;
		}
		var p = mc.player;
		float size = c.petSize / 100f;
		double rad = Math.toRadians(p.getYRot());
		Vec3 forward = new Vec3(-Math.sin(rad), 0, Math.cos(rad));
		Vec3 right = new Vec3(-Math.cos(rad), 0, -Math.sin(rad));
		Vec3 target = p.position().add(right.scale(0.9 + 0.3 * size)).add(forward.scale(-0.5)).add(0, 1.1 + 0.25 * size, 0);
		if (pos == null || pos.distanceTo(target) > 16) {
			pos = target;
			prevPos = target;
			yaw = prevYaw = p.getYRot();
		}
		prevPos = pos;
		prevYaw = yaw;
		pos = pos.add(target.subtract(pos).scale(0.18));
		Vec3 moved = pos.subtract(prevPos);
		double speed = Math.sqrt(moved.x * moved.x + moved.z * moved.z);
		// Faces where it's going when it moves, and the way you face when it's still.
		float want = speed > 0.03 ? (float) Math.toDegrees(Math.atan2(-moved.x, moved.z)) : p.getYRot();
		float diff = ((want - yaw) % 360 + 540) % 360 - 180;
		yaw += diff * 0.25f;
		walkSpeed = Math.min(1f, (float) speed * 4f);
		walk += walkSpeed * 0.9f;
	}

	// ------------------------------------------------------------------ drawing

	/** Builds the entity for the pet kind, again whenever the kind or the world changes. */
	private static Entity entity(Minecraft mc, Config.PetKind kind) {
		if (entity != null && entityKind == kind && entityLevel == mc.level) return entity;
		entity = null;
		entityKind = kind;
		entityLevel = mc.level;
		EntityType<?> type = switch (kind) {
			case CAT -> EntityType.CAT;
			case DOG -> EntityType.WOLF;
			case DRAGON -> EntityType.ENDER_DRAGON;
			case CUSTOM -> null;
		};
		if (type == null) return null;
		try {
			entity = type.create(mc.level, EntitySpawnReason.LOAD);
			if (entity instanceof AgeableMob baby) baby.setBaby(true);
			if (entity != null) entity.setSilent(true);
		} catch (Exception e) {
			Zenith.LOG.warn("Couldn't make the pet", e);
		}
		return entity;
	}

	public static void draw(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		Config c = Config.get();
		if (!c.petEnabled || pos == null || mc.player == null || mc.options.hideGui || mc.level == null) return;
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		Vec3 at = prevPos.lerp(pos, pt);
		float time = (mc.player.tickCount + pt) / 20f;
		at = at.add(0, Math.sin(time * 2.2) * 0.08, 0);
		float petYaw = prevYaw + (((yaw - prevYaw) % 360 + 540) % 360 - 180) * pt;

		Camera camera = mc.gameRenderer.getMainCamera();
		Vec3 eye = camera.position();
		Vec3 d = at.subtract(eye);
		Vector3fc f = camera.forwardVector(), up = camera.upVector(), left = camera.leftVector();
		double z = d.x * f.x() + d.y * f.y() + d.z * f.z();
		if (z < 0.25) return; // behind you, or right in your face
		double sx = d.x * left.x() + d.y * left.y() + d.z * left.z();
		double sy = d.x * up.x() + d.y * up.y() + d.z * up.z();
		int w = g.guiWidth(), h = g.guiHeight();
		double tan = Math.tan(Math.toRadians(camera.getFov()) / 2);
		double aspect = w / (double) h;
		double ndcX = -sx / (z * tan * aspect), ndcY = sy / (z * tan);
		if (Math.abs(ndcX) > 1.6 || Math.abs(ndcY) > 1.6) return;
		int cx = (int) Math.round((ndcX + 1) / 2 * w), cy = (int) Math.round((1 - ndcY) / 2 * h);
		float perBlock = (float) (h / (2 * z * tan));
		float size = c.petSize / 100f;
		float tall = 0.55f * size * perBlock; // the pet's height on screen, in GUI pixels
		if (tall < 2) return;

		float relYaw = petYaw - camera.yRot();
		if (c.pet == Config.PetKind.CUSTOM) {
			Choice choice = current();
			if (choice == null) return;
			if (choice.skin) drawSkin(g, choice, cx, cy, tall * 1.6f, relYaw, camera.xRot(), time);
			else drawPicture(g, choice, cx, cy, tall * 1.3f, time);
		} else {
			Entity e = entity(mc, c.pet);
			if (e == null) return;
			e.setPos(at.x, at.y, at.z);
			EntityRenderState state = mc.getEntityRenderDispatcher().getRenderer(e).createRenderState(e, pt);
			state.shadowPieces.clear();
			state.outlineColor = 0;
			state.nameTag = null;
			float height = c.pet == Config.PetKind.DRAGON ? tall * 1.4f : tall;
			if (state instanceof LivingEntityRenderState living) {
				living.bodyRot = 180;
				living.yRot = 0;
				living.xRot = 0;
				living.walkAnimationPos = walk;
				living.walkAnimationSpeed = walkSpeed * 0.6f;
				living.ageInTicks = time * 20;
			}
			if (state instanceof EnderDragonRenderState dragon) dragon.flapTime = time * 0.9f;
			entity(g, state, cx, cy, height, relYaw, camera.xRot(), c.pet == Config.PetKind.DRAGON);
		}
		if (!c.petName.isBlank()) {
			Draw.outlinedCentered(g, mc.font, c.petName.trim(), cx, Math.round(cy - tall * 0.75f) - 12, 0xFFFFFFFF, 0xC0000000, 0);
		}
	}

	/** Draws an entity's state centred on (cx, cy), {@code tall} pixels high, turned to face the way the pet faces. */
	private static void entity(GuiGraphicsExtractor g, EntityRenderState state, int cx, int cy, float tall, float relYaw, float pitch, boolean dragon) {
		float bbH = Math.max(0.1f, state.boundingBoxHeight);
		float scale = tall / bbH;
		Quaternionf camera = new Quaternionf().rotateX((float) Math.toRadians(pitch * 0.6f));
		// The dragon's model faces the other way to the cat's and the wolf's.
		Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI).mul(camera).rotateY((float) Math.toRadians(-relYaw + (dragon ? 0 : 180)));
		int half = Math.round(Math.max(tall * (dragon ? 2.6f : 1.4f), 8));
		g.entity(state, scale, new Vector3f(0, bbH / 2, 0), rotation, camera, cx - half, cy - half, cx + half, cy + half);
	}

	/** A mini player in your skin, arms and legs swinging as it follows you. */
	private static void drawSkin(GuiGraphicsExtractor g, Choice choice, int cx, int cy, float tall, float relYaw, float pitch, float time) {
		AvatarRenderState state = new AvatarRenderState();
		ClientAsset.Texture body = new ClientAsset.ResourceTexture(choice.texture, choice.texture);
		state.skin = PlayerSkin.insecure(body, null, null, choice.slim ? PlayerModelType.SLIM : PlayerModelType.WIDE);
		state.showHat = state.showJacket = state.showLeftPants = state.showRightPants = state.showLeftSleeve = state.showRightSleeve = true;
		state.showCape = false;
		state.id = -1;
		state.boundingBoxWidth = 0.6f;
		state.boundingBoxHeight = 1.8f;
		state.bodyRot = 180;
		state.yRot = 0;
		state.walkAnimationPos = walk;
		state.walkAnimationSpeed = Math.max(0.15f, walkSpeed * 0.6f);
		state.ageInTicks = time * 20;
		entity(g, state, cx, cy, tall, relYaw, pitch, false);
	}

	/** A picture, swaying gently. */
	private static void drawPicture(GuiGraphicsExtractor g, Choice choice, int cx, int cy, float tall, float time) {
		float s = tall / choice.height;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(cx, cy);
		pose.rotate((float) Math.sin(time * 1.7) * 0.08f);
		pose.scale(s, s);
		g.blit(RenderPipelines.GUI_TEXTURED, choice.texture, -choice.width / 2, -choice.height / 2, 0, 0, choice.width, choice.height, choice.width, choice.height);
		pose.popMatrix();
	}
}
