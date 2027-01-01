package dev.zenith.feature.fx;

import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.zenith.Config;
import dev.zenith.feature.emote.Move;
import dev.zenith.cape.WaveyCloth;
import dev.zenith.share.Looks;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The free particle cosmetics on players. They're drawn as part of the wearer, so they move and turn exactly with them
 * and pass properly in front of and behind the body. Other Zenith users' choices arrive through {@link Looks}.
 */
public final class ParticleCosmetics {
	/** The menu's own figure, which carries what to draw on it. */
	public static final class PreviewState extends AvatarRenderState {
		public final List<Config.Fx> worn = new ArrayList<>();
		public double time;
	}

	private static final double RANGE = 40;
	private static final int MOST = 16;
	/** How long someone else's picture is kept, in milliseconds, before it's drawn anew. */
	private static final long KEEP = 30;
	/** Your own is drawn anew this often: as smooth as it gets, without doing it twice for one picture on a fast screen. */
	private static final long KEEP_OWN = 12;
	/** With a crowd of them, how long drawing others anew may take out of one frame, in nanoseconds, and how stale one may get, in milliseconds. */
	private static final long SPEND = 800_000, STALE = 150;
	private static double lastFrame;
	private static long spent;
	private static final double EYES = 1.62, CROUCHED = 1.4;

	/** Set while a player is being drawn on a menu. */
	public static boolean onMenu;
	private static RenderType type, solid;
	private static final boolean SHADERS = FabricLoader.getInstance().isModLoaded("iris");
	private static volatile Set<UUID> nearest = Set.of();

	private record Kept(Glow glow, long at) {
	}

	private static final Map<String, Kept> KEPT = new HashMap<>();

	private ParticleCosmetics() {
	}

	private static long saluteUntil;
	public static void salute() { saluteUntil=Util.getMillis()+3200; }
	private static final Config.Fx POLAR=polar();
	private static Config.Fx polar() {
		var fx=Config.Fx.of(Effects.byId("stars"));
		fx.color=0x63EDFF; fx.color2=0xC284FF;
		return fx;
	}
	public static void init() {
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((entity, renderer, helper, context) -> {
			if (renderer instanceof AvatarRenderer<?> avatar) helper.register(new Layer(avatar));
		});
		ClientTickEvents.END_CLIENT_TICK.register(ParticleCosmetics::tick);
	}

	/** Picks whose effects are shown: the nearest few, so a full hub stays smooth. */
	private static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null) {
			nearest = Set.of();
			KEPT.clear();
			return;
		}
		if (mc.level.getGameTime() % 10 != 0) return;
		List<Player> found = new ArrayList<>();
		if (Config.get().fxOthers) for (Player p : mc.level.players()) {
			if (p == mc.player || dev.zenith.feature.HideSpawnPlayers.hidden(p) || p.distanceToSqr(mc.player) > RANGE * RANGE) continue;
			for (Effects.Slot slot : Effects.Slot.values()) {
				Config.Fx fx = Looks.fx(p.getUUID(), slot);
				if (fx == null || fx.style.isEmpty()) continue;
				found.add(p);
				break;
			}
		}
		found.sort(Comparator.comparingDouble(p -> p.distanceToSqr(mc.player)));
		Set<UUID> ids = new HashSet<>();
		for (Player p : found.subList(0, Math.min(MOST, found.size()))) ids.add(p.getUUID());
		nearest = ids;
		long now = Util.getMillis();
		KEPT.values().removeIf(k -> now - k.at > 2000);
	}

	/** How far a player's name tag moves up to clear what's worn on their head. */
	public static double lift(Player p) {
		Minecraft mc = Minecraft.getInstance();
		Config.Fx fx = p == mc.player ? Config.get().fx(Effects.Slot.HEAD) : Config.get().fxOthers ? Looks.fx(p.getUUID(), Effects.Slot.HEAD) : null;
		if (fx == null || fx.style.isEmpty() || p.isInvisible()) return 0;
		Effects.Style style = Effects.byId(Effects.Slot.HEAD, fx.style);
		return style == null ? 0 : Math.max(0, style.lift() * Math.max(1, fx.size / 100.0) + fx.height / 100.0);
	}

	/** Whether this player wears wings or a cape made of particles, so their other cape isn't drawn through them. */
	public static boolean caped(AvatarRenderState state) {
		if (state instanceof PreviewState preview) return preview.worn.stream().anyMatch(fx -> Effects.hidesCape(fx.style));
		Minecraft mc = Minecraft.getInstance();
		if (onMenu || mc.level == null || !(mc.level.getEntity(state.id) instanceof Player p)) return false;
		Config.Fx fx = p == mc.player ? Config.get().fx(Effects.Slot.BACK) : nearest.contains(p.getUUID()) ? Looks.fx(p.getUUID(), Effects.Slot.BACK) : null;
		return fx != null && Effects.hidesCape(fx.style);
	}

	static RenderType type() {
		GlowAtlas.get();
		// The game's own glowing-eyes drawing: full brightness, see-through, and shader packs know it.
		if (type == null) type = RenderType.create("zenith_cosmetics", RenderSetup.builder(RenderPipelines.EYES)
				.withTexture("Sampler0", GlowAtlas.ID, GlowAtlas::smooth).sortOnUpload().createRenderSetup());
		return type;
	}

	/**
	 * What's solid in a cosmetic is drawn with the solid world first, so portals, floating text and other see-through
	 * things behind it stay behind it. Null with a shader pack mod, which wouldn't know this way of drawing.
	 */
	static RenderType solid() {
		if (SHADERS) return null;
		if (solid == null) solid = RenderType.create("zenith_cosmetics_solid", RenderSetup.builder(RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
				.withLocation(Identifier.fromNamespaceAndPath("zenith", "pipeline/cosmetics_solid")).withVertexShader("core/entity").withFragmentShader("core/entity")
				.withShaderDefine("EMISSIVE").withShaderDefine("NO_OVERLAY").withShaderDefine("NO_CARDINAL_LIGHTING").withShaderDefine("ALPHA_CUTOUT", 0.9f)
				.withSampler("Sampler0").withCull(false).withVertexFormat(DefaultVertexFormat.ENTITY, VertexFormat.Mode.QUADS)
				.withDepthStencilState(DepthStencilState.DEFAULT).build()).withTexture("Sampler0", GlowAtlas.ID, GlowAtlas::smooth).createRenderSetup());
		return solid;
	}

	private static final class Layer extends RenderLayer<AvatarRenderState, PlayerModel> {
		Layer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
			super(parent);
		}

		@Override
		public void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
			if (state.isInvisible || state.isSpectator) return;
			Move.Frame frame=Move.frame(state);
			if (frame!=null && frame.move().effects() && (state instanceof Move.Preview preview ? !preview.thumbnail : !onMenu)) {
				// Undo the dancer's root displacement so the orbits stay centered during steps.
				float[] p=frame.pose();
				pose.pushPose();
				pose.translate(0,1.501f,0);
				pose.mulPose(com.mojang.math.Axis.YP.rotation(-p[2]));
				pose.translate(-p[0]/16f,-1.501f-p[1]/16f,0);
				Looking look=looking(pose,state,state instanceof Move.Preview);
				pose.popPose();
				double detail=look.flat?1:Math.clamp(8/Math.max(1,look.eye.length()),.35,1);
				var glow=new Glow(POLAR,frame.age()*.001,detail,look.right,look.up,look.eye,look.flat);
				DanceEffects.draw(glow,frame);
				draw(look,collector,glow);
			}
			if (state instanceof PreviewState preview) {
				Looking look = looking(pose, state, true);
				for (Config.Fx fx : preview.worn) {
					Effects.Style style = Effects.byId(fx.style);
					if (style != null) draw(look, collector, build(style, fx, preview.time, 1, look, EYES, state, 0));
				}
				return;
			}
			if (onMenu) return;
			Minecraft mc = Minecraft.getInstance();
			if (mc.level == null || mc.player == null || !(mc.level.getEntity(state.id) instanceof Player p)) return;
			boolean me = p == mc.player;
			// Yours would sit in front of your eyes.
			if (me ? mc.options.getCameraType().isFirstPerson() : !nearest.contains(p.getUUID())) return;
			Looking look = null;
			float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
			double time = (mc.level.getGameTime() % 1_000_000 + partial) / 20.0 + (p.getUUID().hashCode() & 255) / 40.0;
			if (me && Util.getMillis()<saluteUntil) {
				look=looking(pose,state,false);
				double t=1-(saluteUntil-Util.getMillis())/3200.0;
				Glow glow=new Glow(POLAR,t,1,look.right,look.up,look.eye,false);
				for(int i=0;i<12;i++) {
					double a=i*Math.PI/6+2*t,r=(.45+.18*(i%2))*Math.sin(t*Math.PI);
					glow.shine(Math.cos(a)*r,2.05+t+.18*Math.sin(3*a),Math.sin(a)*r,.28,glow.c(i%2,Math.sin(t*Math.PI)));
				}
				draw(look,collector,glow);
			}
			for (Effects.Slot slot : Effects.Slot.values()) {
				Config.Fx fx = me && slot==Effects.Slot.HEAD && dev.zenith.feature.price.Achievements.wearing(dev.zenith.feature.price.Achievements.Reward.STARS)
						? POLAR : me ? Config.get().fx(slot) : Looks.fx(p.getUUID(), slot);
				Effects.Style style = fx == null || fx.style.isEmpty() ? null : Effects.byId(slot, fx.style);
				if (style == null) continue;
				if (look == null) look = looking(pose, state, false);
				double eye = state.isCrouching ? CROUCHED : EYES;
				String key = p.getUUID() + slot.name() + fx.style + state.isCrouching;
				Kept kept = KEPT.get(key);
				long now = Util.getMillis(), age = kept == null ? Long.MAX_VALUE : now - kept.at;
				double moment = mc.level.getGameTime() + (double) partial;
				if (moment != lastFrame) {
					lastFrame = moment;
					spent = 0;
				}
				if (me ? age >= KEEP_OWN : age > KEEP && (spent < SPEND || age > STALE)) {
					long from = System.nanoTime();
					// With more than a few of them, the finer parts of each are fewer.
					double detail = me ? 1 : Math.clamp((1.1 - look.eye.length() / 30) * Math.min(1, Math.sqrt(4.0 / Math.max(1, nearest.size()))), 0.3, 0.8);
					KEPT.put(key, kept = new Kept(build(style, fx, time, detail, look, eye, state, kept == null ? 0 : kept.glow.count()), now));
					if (!me) spent += System.nanoTime() - from;
				}
				draw(look, collector, kept.glow);
			}
		}
	}

	/** Where the wearer's feet are drawn, and where the viewer is as seen from there. */
	private record Looking(PoseStack pose, Vector3f right, Vector3f up, Vector3f eye, boolean flat) {
	}

	private static Looking looking(PoseStack at, AvatarRenderState state, boolean menu) {
		PoseStack pose = new PoseStack();
		pose.last().set(at.last());
		// From the model's own space (upside down, back to front, a little smaller) to blocks from the feet.
		float s = -1 / 0.9375f;
		pose.translate(0, 1.501f, 0);
		pose.scale(s, s, s);
		Matrix4f back = new Matrix4f(pose.last().pose()).invert();
		if (menu) return new Looking(pose, back.transformDirection(new Vector3f(1, 0, 0)).normalize(), back.transformDirection(new Vector3f(0, -1, 0)).normalize(),
				back.transformDirection(new Vector3f(0, 0, 1)).normalize(), true);
		var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
		return new Looking(pose, back.transformDirection(new Vector3f(camera.leftVector()).negate()).normalize(),
				back.transformDirection(new Vector3f(camera.upVector())).normalize(), back.transformPosition(new Vector3f()), false);
	}

	private static Glow build(Effects.Style style, Config.Fx fx, double time, double detail, Looking look, double eye, AvatarRenderState state, int usual) {
		Glow glow = new Glow(fx, time, detail, look.right, look.up, look.eye, look.flat);
		glow.room(usual);
		// Hanging the way the game's own cape does.
		glow.sway = 6 + state.capeLean / 2 + state.capeFlap + (state.isCrouching ? 32 : 0);
		glow.crouched = state.isCrouching;
		glow.sweep = state.capeLean2 / 2;
		if (Effects.cape(style.id())) {
			Config c = Config.get();
			Player me = Minecraft.getInstance().player;
			// Your own switch is for your own cape; everyone else's always moves.
			if (state instanceof PreviewState) glow.cloth = c.fxWavy ? WaveyCloth.breeze(22, time, c.fxWave) : null;
			else if (c.fxWavy || me == null || state.id != me.getId()) glow.cloth = WaveyCloth.chain(state.id, 22, c.fxWave, true, state.isCrouching);
		}
		Effects.draw(style, fx, glow, eye);
		return glow;
	}

	private static void draw(Looking look, SubmitNodeCollector collector, Glow glow) {
		if (glow.count() == 0) return;
		submit(look.pose, collector, glow);
	}

	static void submit(PoseStack pose, SubmitNodeCollector collector, Glow glow) {
		boolean solid = solid() != null && glow.solid();
		if (solid) collector.submitCustomGeometry(pose, solid(), glow::writeSolid);
		collector.submitCustomGeometry(pose, type(), (at, out) -> glow.write(at, out, solid));
	}
}
