package dev.zenith.feature.fx;

import dev.zenith.Config;
import dev.zenith.share.Looks;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/**
 * The free particle cosmetics in the world. Each worn effect is a set of client-only particles that stay with their
 * wearer and are moved every frame by {@link Effects}. Other Zenith users' choices arrive through {@link Looks}.
 */
public final class ParticleCosmetics {
	private static final double RANGE = 40;
	private static final Map<String, Rig> RIGS = new HashMap<>();
	private static long tick;

	private ParticleCosmetics() {
	}

	private static final class Rig {
		Effects.Style style;
		Config.Fx fx;
		Player wearer;
		ClientLevel level;
		MoteParticle[] motes;
		long seen;

		void remove() {
			for (MoteParticle m : motes) m.remove();
		}
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(ParticleCosmetics::tick);
	}

	private static void tick(Minecraft mc) {
		tick++;
		if (mc.level == null || mc.player == null) {
			RIGS.clear();
			return;
		}
		if (mc.isPaused()) return;
		int others = 0;
		for (Player p : mc.level.players()) {
			if (p.isInvisible() || p.isSpectator() || p.distanceToSqr(mc.player) > RANGE * RANGE) continue;
			boolean me = p == mc.player;
			boolean firstPerson = me && mc.options.getCameraType().isFirstPerson();
			boolean any = false;
			for (Effects.Slot slot : Effects.Slot.values()) {
				Config.Fx fx = me ? Config.get().fx(slot) : Config.get().fxOthers ? Looks.fx(p.getUUID(), slot) : null;
				if (fx == null || fx.style.isEmpty()) continue;
				// Yours would sit in front of your eyes.
				if (firstPerson) continue;
				if (!me && others >= 20) continue;
				Effects.Style style = Effects.byId(slot, fx.style);
				if (style == null) continue;
				any = true;
				keep(mc, p, slot, style, fx);
			}
			if (any && !me) others++;
		}
		RIGS.values().removeIf(r -> {
			if (r.seen == tick) return false;
			r.remove();
			return true;
		});
	}

	/** How far a player's name tag moves up to clear what's worn on their head. */
	public static double lift(Player p) {
		Minecraft mc = Minecraft.getInstance();
		Config.Fx fx = p == mc.player ? Config.get().fx(Effects.Slot.HEAD) : Config.get().fxOthers ? Looks.fx(p.getUUID(), Effects.Slot.HEAD) : null;
		if (fx == null || fx.style.isEmpty() || p.isInvisible()) return 0;
		Effects.Style style = Effects.byId(Effects.Slot.HEAD, fx.style);
		return style == null ? 0 : style.lift() * Math.max(1, fx.size / 100.0);
	}

	private static void keep(Minecraft mc, Player p, Effects.Slot slot, Effects.Style style, Config.Fx fx) {
		String key = p.getUUID() + "/" + slot;
		Rig rig = RIGS.get(key);
		if (rig == null || rig.style != style || rig.level != mc.level || rig.wearer != p || !rig.motes[0].isAlive()) {
			if (rig != null) rig.remove();
			rig = new Rig();
			rig.style = style;
			rig.level = mc.level;
			rig.wearer = p;
			rig.fx = fx;
			rig.motes = new MoteParticle[style.count()];
			TextureAtlasSprite first = sprite(Effects.Sprite.ORB);
			for (int i = 0; i < rig.motes.length; i++) {
				rig.motes[i] = new MoteParticle(mc.level, rig, i, first);
				rig.motes[i].place(1f);
				mc.particleEngine.add(rig.motes[i]);
			}
			RIGS.put(key, rig);
		}
		rig.fx = fx;
		rig.seen = tick;
		for (MoteParticle m : rig.motes) m.idle = 0;
	}

	private static TextureAtlasSprite sprite(Effects.Sprite s) {
		return Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.PARTICLES)
				.getSprite(Identifier.fromNamespaceAndPath(dev.zenith.Zenith.ID, s.file()));
	}

	private static final class MoteParticle extends SingleQuadParticle {
		private final Rig rig;
		private final int index;
		private final Effects.Mote mote = new Effects.Mote();
		private Effects.Sprite shown = Effects.Sprite.ORB;
		private int idle;

		MoteParticle(ClientLevel level, Rig rig, int index, TextureAtlasSprite sprite) {
			super(level, rig.wearer.getX(), rig.wearer.getY(), rig.wearer.getZ(), sprite);
			this.rig = rig;
			this.index = index;
			this.hasPhysics = false;
			setLifetime(Integer.MAX_VALUE);
		}

		/** Where it belongs this instant, following the wearer as smoothly as they're drawn. */
		void place(float partial) {
			Player p = rig.wearer;
			double t = (level.getGameTime() % 1_000_000 + partial) / 20.0 + (p.getUUID().hashCode() & 255) / 40.0;
			Effects.place(rig.style, index, t, p.getEyeHeight(), mote);
			double scale = rig.fx.size / 100.0;
			float yaw = Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot) * Mth.DEG_TO_RAD;
			double sin = Math.sin(yaw), cos = Math.cos(yaw);
			Vec3 at = p.getPosition(partial);
			x = xo = at.x - cos * mote.right - sin * mote.ahead;
			y = yo = at.y + mote.up;
			z = zo = at.z - sin * mote.right + cos * mote.ahead;
			quadSize = (float) (mote.size * 0.6 * scale);
			int rgb = Effects.color(rig.fx.color, rig.fx.color2, rig.fx.rainbow, mote, index, rig.motes.length, t);
			setColor((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f);
			alpha = mote.alpha;
			roll = oRoll = turn(mote, sin, cos);
			if (mote.sprite != shown) {
				shown = mote.sprite;
				setSprite(sprite(shown));
			}
		}

		/** The turn, as seen by the camera, that points the picture's top along the mote's direction. */
		private float turn(Effects.Mote mote, double sin, double cos) {
			if (mote.dirRight == 0 && mote.dirUp == 0 && mote.dirAhead == 0) return 0;
			double dx = -cos * mote.dirRight - sin * mote.dirAhead, dy = mote.dirUp, dz = -sin * mote.dirRight + cos * mote.dirAhead;
			Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
			var left = camera.leftVector();
			var up = camera.upVector();
			return (float) Math.atan2(dx * left.x() + dy * left.y() + dz * left.z(), dx * up.x() + dy * up.y() + dz * up.z());
		}

		@Override
		public void tick() {
			// Nobody wearing it any more.
			if (++idle > 3) remove();
			else place(1f);
		}

		@Override
		public void extract(QuadParticleRenderState state, Camera camera, float partial) {
			// Yours go the moment you switch to first person, not when the particle engine next tidies up.
			Minecraft mc = Minecraft.getInstance();
			if (rig.wearer == mc.player && mc.options.getCameraType().isFirstPerson()) return;
			place(partial);
			super.extract(state, camera, partial);
		}

		@Override
		protected Layer getLayer() {
			return Layer.TRANSLUCENT;
		}

		@Override
		protected int getLightCoords(float partial) {
			return 0xF000F0;
		}
	}
}
