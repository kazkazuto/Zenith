package dev.zenith.core;

import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

/**
 * The game's own Glowing outline, in any color, for mobs a feature picks; unlike the game's, walls hide it. The game
 * draws glowing mobs as flat shapes on a picture of their own and traces the edges of that. Ours go on the same
 * picture, but only where the blocks already drawn aren't in front.
 */
public final class MobGlow {
	/** How our mobs are told from ones the server lights up: the glow's color ignores its opacity, and the game's is always 255. */
	private static final int MARK = 0xFE000000;
	private static final List<ToIntFunction<Entity>> SOURCES = new ArrayList<>();
	private static final Map<RenderType, RenderType> TYPES = new IdentityHashMap<>();
	private static RenderPipeline cull, noCull;

	private MobGlow() {
	}

	/** Asked about every mob in view, each frame: its glow's 0xRRGGBB, or -1 for none. */
	public static void add(ToIntFunction<Entity> source) {
		SOURCES.add(source);
	}

	public static void mark(Entity e, EntityRenderState state) {
		if (state == null || e.isInvisible()) return;
		for (ToIntFunction<Entity> source : SOURCES) {
			int rgb = source.applyAsInt(e);
			if (rgb < 0) continue;
			state.outlineColor = MARK | rgb & 0xFFFFFF;
			return;
		}
	}

	public static boolean marked(int color) {
		return (color & 0xFF000000) == MARK;
	}

	/** Once the blocks are drawn and before any mob is: gives the outlines' picture the blocks' distances. */
	public static void before(List<EntityRenderState> mobs, com.mojang.blaze3d.pipeline.RenderTarget outlines) {
		if (outlines == null || mobs.stream().noneMatch(s -> marked(s.outlineColor))) return;
		var main = Minecraft.getInstance().getMainRenderTarget();
		if (main.width == outlines.width && main.height == outlines.height) outlines.copyDepthFrom(main);
	}

	/** The same outline drawing with walls in the way. */
	public static RenderType hiddenByWalls(RenderType outline) {
		return TYPES.computeIfAbsent(outline, type -> {
			var from = type.state;
			var to = RenderSetup.builder(from.pipeline.isCull() ? pipeline(true) : pipeline(false));
			from.textures.forEach((name, t) -> to.withTexture(name, t.location(), t.sampler()));
			return RenderType.create("zenith_mob_glow", to.setOutputTarget(OutputTarget.OUTLINE_TARGET).setOutline(RenderSetup.OutlineProperty.IS_OUTLINE).createRenderSetup());
		});
	}

	private static RenderPipeline pipeline(boolean culled) {
		if (cull == null) {
			cull = make("mob_glow_cull", true);
			noCull = make("mob_glow", false);
		}
		return culled ? cull : noCull;
	}

	private static RenderPipeline make(String name, boolean culled) {
		return RenderPipeline.builder(RenderPipelines.OUTLINE_SNIPPET).withLocation(Identifier.fromNamespaceAndPath("zenith", "pipeline/" + name)).withCull(culled)
				.withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false)).build();
	}
}
