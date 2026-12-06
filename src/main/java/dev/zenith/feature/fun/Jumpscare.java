package dev.zenith.feature.fun;

import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.ui.Anim;
import dev.zenith.ui.Draw;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Jumpscares: every second there's a 1 in N chance (you pick N) that a mob's face lunges at the screen with its
 * scream: a creeper hissing then blowing up, an enderman, a ghast, the warden or a spider.
 */
public final class Jumpscare {
	public enum Kind {CREEPER, ENDERMAN, GHAST, WARDEN, SPIDER}

	private static final long LENGTH = 1_400;
	private static final Random RANDOM = new Random();
	private static final Sfx SFX = new Sfx();
	private static long startedAt = -1;
	private static Kind kind = Kind.CREEPER;
	private static int ticks;

	private Jumpscare() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			Config c = Config.get();
			if (!c.jumpscares || mc.player == null || mc.level == null || showing()) return;
			if (++ticks < 20) return;
			ticks = 0;
			if (RANDOM.nextInt(Math.max(1, c.jumpscareOdds)) == 0) scare(null);
		});
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(Zenith.ID, "jumpscare"), (g, d) -> draw(g));
	}

	public static boolean enabled(Kind k) {
		Config c = Config.get();
		return switch (k) {
			case CREEPER -> c.scareCreeper;
			case ENDERMAN -> c.scareEnderman;
			case GHAST -> c.scareGhast;
			case WARDEN -> c.scareWarden;
			case SPIDER -> c.scareSpider;
		};
	}

	/** Scares you now: with {@code which}, or a random one of those switched on. */
	public static void scare(Kind which) {
		if (which == null) {
			List<Kind> on = new ArrayList<>();
			for (Kind k : Kind.values()) if (enabled(k)) on.add(k);
			if (on.isEmpty()) return;
			which = on.get(RANDOM.nextInt(on.size()));
		}
		kind = which;
		long now = Util.getMillis();
		startedAt = now;
		SFX.start(now, switch (which) {
			case CREEPER -> List.of(new Sfx.Cue(0, SoundEvents.CREEPER_PRIMED, 0.9f, 1f), new Sfx.Cue(0, SoundEvents.CREEPER_PRIMED, 0.6f, 1f),
					new Sfx.Cue(650, SoundEvents.GENERIC_EXPLODE.value(), 0.8f, 1f), new Sfx.Cue(650, SoundEvents.GENERIC_EXPLODE.value(), 0.6f, 1f));
			case ENDERMAN -> List.of(new Sfx.Cue(0, SoundEvents.ENDERMAN_STARE, 1f, 1f), new Sfx.Cue(0, SoundEvents.ENDERMAN_SCREAM, 0.8f, 1f),
					new Sfx.Cue(150, SoundEvents.ENDERMAN_SCREAM, 0.6f, 1f));
			case GHAST -> List.of(new Sfx.Cue(0, SoundEvents.GHAST_SCREAM, 0.8f, 1f), new Sfx.Cue(80, SoundEvents.GHAST_HURT, 0.7f, 1f),
					new Sfx.Cue(200, SoundEvents.GHAST_SCREAM, 0.6f, 1f));
			case WARDEN -> List.of(new Sfx.Cue(0, SoundEvents.WARDEN_ROAR, 0.9f, 1f), new Sfx.Cue(0, SoundEvents.WARDEN_HEARTBEAT, 0.8f, 1f),
					new Sfx.Cue(350, SoundEvents.WARDEN_SONIC_BOOM, 0.8f, 1f));
			case SPIDER -> List.of(new Sfx.Cue(0, SoundEvents.SPIDER_AMBIENT, 0.6f, 1f), new Sfx.Cue(0, SoundEvents.SPIDER_HURT, 0.5f, 1f),
					new Sfx.Cue(120, SoundEvents.SPIDER_AMBIENT, 0.8f, 1f));
		});
	}

	public static boolean showing() {
		return startedAt >= 0 && Util.getMillis() - startedAt < LENGTH;
	}

	/** Where each face is on its texture: file, texture size, the face's corner and size, and an eyes layer if it glows. */
	private record Face(String file, int texW, int texH, int u, int v, int size, String eyes) {
	}

	private static Face face(Kind k) {
		return switch (k) {
			case CREEPER -> new Face("creeper/creeper", 64, 32, 8, 8, 8, null);
			case ENDERMAN -> new Face("enderman/enderman", 64, 32, 8, 8, 8, "enderman/enderman_eyes");
			case GHAST -> new Face("ghast/ghast_shooting", 128, 64, 32, 32, 32, null);
			case WARDEN -> new Face("warden/warden", 128, 128, 10, 42, 16, "warden/warden_bioluminescent_layer");
			case SPIDER -> new Face("spider/spider", 64, 32, 40, 12, 8, "spider/spider_eyes");
		};
	}

	static void draw(GuiGraphicsExtractor g) {
		if (startedAt < 0) return;
		long now = Util.getMillis(), t = now - startedAt;
		SFX.tick(now);
		if (t >= LENGTH) {
			startedAt = -1;
			return;
		}
		int w = g.guiWidth(), h = g.guiHeight();
		float out = t > LENGTH - 300 ? (LENGTH - t) / 300f : 1f;
		// Black behind it, at once.
		Draw.rect(g, 0, 0, w, h, Anim.withAlpha(0xFF000000, 0.92f * out));
		// The face lunges in from small to past the edges in a tenth of a second, then keeps creeping closer, shaking.
		float lunge = t < 110 ? t / 110f : 1f;
		float grow = 0.35f + 0.85f * (float) Math.sin(lunge * Math.PI / 2) + (t - 110) / 1000f * 0.12f;
		int size = Math.round(Math.min(w, h) * grow * 1.05f);
		float shakeAmt = t < 900 ? 9f : 4f;
		int sx = Math.round((RANDOM.nextFloat() - 0.5f) * shakeAmt * 2), sy = Math.round((RANDOM.nextFloat() - 0.5f) * shakeAmt * 2);
		int x = (w - size) / 2 + sx, y = (h - size) / 2 + sy;
		Face f = face(kind);
		int tint = Anim.withAlpha(0xFFFFFFFF, out);
		// The creeper swells and flashes white before it goes off, like a lit one.
		if (kind == Kind.CREEPER && t > 350 && t < 650 && (t / 70) % 2 == 0) tint = Anim.withAlpha(0xFFFFFFFF, out);
		g.blit(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("textures/entity/" + f.file() + ".png"), x, y, f.u(), f.v(), size, size, f.size(), f.size(), f.texW(), f.texH(), tint);
		if (kind == Kind.CREEPER && t > 350 && t < 650 && (t / 70) % 2 == 0) Draw.rect(g, x, y, size, size, Anim.withAlpha(0xFFFFFFFF, 0.55f * out));
		if (f.eyes() != null)
			g.blit(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("textures/entity/" + f.eyes() + ".png"), x, y, f.u(), f.v(), size, size, f.size(), f.size(), f.texW(), f.texH(), tint);
		// A red flash on the first frames, and the creeper's white blast.
		if (t < 140) Draw.rect(g, 0, 0, w, h, Anim.withAlpha(0xFFFF1010, 0.35f * (1 - t / 140f)));
		if (kind == Kind.CREEPER && t >= 650) {
			float b = 1 - (t - 650) / 750f;
			Draw.rect(g, 0, 0, w, h, Anim.withAlpha(0xFFFFFFFF, Math.max(0, b)));
		}
	}

	public static void stop() {
		startedAt = -1;
		SFX.stop();
	}
}
