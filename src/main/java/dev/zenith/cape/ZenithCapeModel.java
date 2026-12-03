package dev.zenith.cape;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.player.PlayerCapeModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Util;

/**
 * The cape model Zenith draws: the game's own cape, cut into stacked segments that each bend a little more than
 * the one above, so it hangs and swings like cloth. Classic is the vanilla size (16 tall); Long flowing is 24 tall.
 * <p>
 * Texture layout: every segment is a 10-wide, 1-deep box whose six faces sit in a 22-unit-wide column of the
 * picture, segments stacked down it. {@link CapeTexture} paints that picture.
 */
public final class ZenithCapeModel extends PlayerCapeModel {
	/** Units a texture column is wide; a segment's front face starts one unit in. */
	public static final int COLUMN_W = 22;

	public final boolean longShape;
	public final int segments, segHeight;
	private final ModelPart[] parts;

	private ZenithCapeModel(ModelPart root, boolean longShape, int segments, int segHeight) {
		super(root);
		this.longShape = longShape;
		this.segments = segments;
		this.segHeight = segHeight;
		parts = new ModelPart[segments];
		parts[0] = root.getChild("body").getChild("cape");
		for (int i = 1; i < segments; i++) parts[i] = parts[i - 1].getChild("seg" + i);
	}

	public static ZenithCapeModel create(boolean longShape) {
		int segments = longShape ? 8 : 4, segHeight = longShape ? 3 : 4;
		MeshDefinition mesh = PlayerModel.createMesh(CubeDeformation.NONE, false);
		PartDefinition root = mesh.getRoot().clearRecursively();
		PartDefinition body = root.getChild("body");
		PartDefinition prev = null;
		for (int i = 0; i < segments; i++) {
			CubeListBuilder cube = CubeListBuilder.create().texOffs(0, i * (1 + segHeight)).addBox(-5f, 0f, -1f, 10f, segHeight, 1f);
			prev = i == 0
					? body.addOrReplaceChild("cape", cube, PartPose.offsetAndRotation(0f, 0f, 2f, 0f, (float) Math.PI, 0f))
					: prev.addOrReplaceChild("seg" + i, cube, PartPose.offset(0f, segHeight, 0f));
		}
		LayerDefinition def = LayerDefinition.create(mesh, COLUMN_W, segments * (1 + segHeight));
		return new ZenithCapeModel(def.bakeRoot(), longShape, segments, segHeight);
	}

	/** What the model needs to know that the render state doesn't: set just before it's submitted, keyed by entity id. */
	public record Look(boolean physics, int visible) {
	}

	private static final java.util.Map<Integer, Look> LOOKS = new java.util.concurrent.ConcurrentHashMap<>();

	public static void look(int id, Look look) {
		LOOKS.put(id, look);
	}

	@Override
	public void setupAnim(AvatarRenderState state) {
		super.setupAnim(state);
		Look look = LOOKS.getOrDefault(state.id, new Look(true, segments));
		int visible = Math.clamp(look.visible(), 1, segments);
		float t = (Util.getMillis() % 1_000_000L) / 1000f + state.id * 0.37f;
		float flap = state.capeFlap * (float) (Math.PI / 180);
		float drape = look.physics() ? flap * (longShape ? 0.07f : 0.10f) : 0f;
		float moving = Math.min(1f, Math.abs(state.capeFlap) / 25f);
		for (int i = 0; i < segments; i++) {
			parts[i].visible = i < visible;
			if (i == 0) continue;
			float ripple = look.physics() ? (float) Math.sin(t * 2.3f - i * 0.75f) * 0.04f * (0.5f + moving) : 0f;
			float sway = look.physics() ? (float) Math.sin(t * 1.6f - i * 0.6f) * 0.025f * (0.5f + moving) : 0f;
			parts[i].xRot = drape + ripple;
			parts[i].zRot = sway;
		}
	}
}
