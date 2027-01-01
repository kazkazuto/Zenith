package dev.zenith.feature.custom;

import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;
import net.minecraft.world.item.component.ResolvableProfile;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * The frame a head skin is on. Its pictures are fetched a few at a time: there is nothing to draw until the first is
 * there, and it stands still until the last is. A head drawn before its picture arrived would show the game's default face.
 */
final class HeadFrames {
	private static final int AT_ONCE = 16;
	/** The game forgets a picture it hasn't drawn for five minutes, and shows the default face until it's back. */
	private static final int KEEP = 20 * 120;
	private static final Map<String, ResolvableProfile> PROFILES = new HashMap<>();
	private static final Map<String, Fetched> FETCHED = new HashMap<>();
	private static final Map<String, CompletableFuture<?>> LOADING = new HashMap<>();
	private static int ticks;

	/** The frames of a skin that are there. One that couldn't be fetched is left out. */
	private static final class Fetched {
		final List<ResolvableProfile> frames = new ArrayList<>();
		int next;
	}

	private HeadFrames() {
	}

	static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++ticks % KEEP == 0) for (Fetched f : FETCHED.values()) f.frames.forEach(mc.playerSkinRenderCache()::lookup);
		});
	}

	private static ResolvableProfile profile(String texture) {
		return PROFILES.computeIfAbsent(texture, t -> ResolvableProfile.createResolved(new GameProfile(UUID.nameUUIDFromBytes(t.getBytes(StandardCharsets.UTF_8)), "Zenith",
				new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", t))))));
	}

	/** The frame it's on now, or null while it has no picture to show. */
	static ResolvableProfile now(SkinData.Head head) {
		Fetched f = fetch(head, head.textures().size());
		if (f.frames.isEmpty()) return null;
		if (f.next < head.textures().size()) return f.frames.getFirst();
		return f.frames.get((int) (Util.getMillis() / (50L * head.ticks()) % f.frames.size()));
	}

	/** One frame that stays, or null while it has no picture to show. */
	static ResolvableProfile still(SkinData.Head head) {
		Fetched f = fetch(head, 1);
		return f.frames.isEmpty() ? null : f.frames.getFirst();
	}

	/** Fetches on until this many of its frames are there. */
	private static Fetched fetch(SkinData.Head head, int want) {
		List<String> textures = head.textures();
		Fetched f = FETCHED.computeIfAbsent(head.id(), id -> new Fetched());
		while (f.next < textures.size() && (f.next < want || f.frames.isEmpty())) {
			String texture = textures.get(f.next);
			CompletableFuture<?> asked = LOADING.get(texture);
			if (asked == null) {
				LOADING.values().removeIf(CompletableFuture::isDone);
				if (LOADING.size() >= AT_ONCE) break;
				asked = Minecraft.getInstance().playerSkinRenderCache().lookup(profile(texture));
				LOADING.put(texture, asked);
			}
			if (!asked.isDone()) break;
			if (!asked.isCompletedExceptionally() && asked.join() instanceof java.util.Optional<?> got && got.isPresent()) f.frames.add(profile(texture));
			f.next++;
		}
		return f;
	}
}
