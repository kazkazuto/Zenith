package dev.zenith.feature.custom;

import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;
import net.minecraft.world.item.component.ResolvableProfile;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * The frame a moving head skin is on. Its pictures are fetched a few at a time, and it stands still until they are all
 * there: a head drawn before its picture arrived would flash the game's default face.
 */
final class HeadFrames {
	private static final int AT_ONCE = 8;
	private static final Map<String, ResolvableProfile> PROFILES = new HashMap<>();
	/** How many frames of a skin are fetched, by its id. */
	private static final Map<String, Integer> READY = new HashMap<>();
	private static final Map<String, CompletableFuture<?>> LOADING = new HashMap<>();

	private HeadFrames() {
	}

	static ResolvableProfile profile(String texture) {
		return PROFILES.computeIfAbsent(texture, t -> ResolvableProfile.createResolved(new GameProfile(UUID.nameUUIDFromBytes(t.getBytes(StandardCharsets.UTF_8)), "Zenith",
				new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", t))))));
	}

	static ResolvableProfile now(SkinData.Head head) {
		List<String> frames = head.textures();
		if (frames.size() == 1 || !ready(head)) return profile(frames.getFirst());
		return profile(frames.get((int) (Util.getMillis() / (50L * head.ticks()) % frames.size())));
	}

	private static boolean ready(SkinData.Head head) {
		List<String> frames = head.textures();
		int next = READY.getOrDefault(head.id(), 0);
		if (next >= frames.size()) return true;
		while (next < frames.size()) {
			String texture = frames.get(next);
			CompletableFuture<?> asked = LOADING.get(texture);
			if (asked == null) {
				LOADING.values().removeIf(CompletableFuture::isDone);
				if (LOADING.size() >= AT_ONCE) break;
				asked = Minecraft.getInstance().playerSkinRenderCache().lookup(profile(texture));
				LOADING.put(texture, asked);
			}
			// One that couldn't be fetched is passed over; the rest still move.
			if (!asked.isDone()) break;
			next++;
		}
		READY.put(head.id(), next);
		return next >= frames.size();
	}
}
