package dev.zenith.cape;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The menu's live preview: a player in your own skin wearing the cape, turning slowly so you see it from every side. */
public final class CapePreview {
	private CapePreview() {
	}

	public static PlayerSkin skin() {
		Minecraft mc = Minecraft.getInstance();
		try {
			if (mc.getConnection() != null && mc.player != null) {
				var info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
				if (info != null) return info.getSkin();
			}
		} catch (Exception ignored) {
		}
		Identifier steve = Identifier.withDefaultNamespace("textures/entity/player/wide/steve.png");
		return PlayerSkin.insecure(new ClientAsset.ResourceTexture(steve, steve), null, null, PlayerModelType.WIDE);
	}

	/**
	 * Draws the preview centred at (cx, cy), {@code tall} pixels high, wearing {@code capeId}. {@code turn} is the
	 * angle in degrees (0 shows the back); {@code swing} sways the cloth as if walking.
	 */
	public static void draw(GuiGraphicsExtractor g, String capeId, boolean longShape, boolean physics, int cx, int cy, float tall, float turn) {
		Capes.preview(capeId);
		Capes.previewLong = longShape;
		Capes.previewPhysics = physics;
		float time = Util.getMillis() / 1000f;
		AvatarRenderState state = new AvatarRenderState();
		state.skin = skin();
		state.showHat = state.showJacket = state.showLeftPants = state.showRightPants = state.showLeftSleeve = state.showRightSleeve = true;
		state.showCape = true;
		state.id = Capes.PREVIEW_ID;
		state.boundingBoxWidth = 0.6f;
		state.boundingBoxHeight = 1.8f;
		state.bodyRot = 180;
		state.yRot = 0;
		state.ageInTicks = time * 20;
		state.capeFlap = physics ? 8f + (float) Math.sin(time * 1.8) * 6f : 0f;
		state.capeLean = physics ? 3f + (float) Math.sin(time * 1.1) * 2f : 0f;
		float scale = tall / state.boundingBoxHeight;
		Quaternionf camera = new Quaternionf().rotateX((float) Math.toRadians(-4));
		Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI).mul(camera).rotateY((float) Math.toRadians(-turn));
		int half = Math.round(tall * 0.9f);
		g.entity(state, scale, new Vector3f(0, state.boundingBoxHeight / 2, 0), rotation, camera, cx - half, cy - half, cx + half, cy + half);
	}

	/** A close-up of your head wearing a head pet, turned {@code turn} degrees (0 faces you). */
	public static void drawPet(GuiGraphicsExtractor g, String kind, int cx, int cy, float tall, float turn, float zoom) {
		dev.zenith.feature.HeadPets.preview = kind;
		float time = Util.getMillis() / 1000f;
		AvatarRenderState state = new AvatarRenderState();
		state.skin = skin();
		state.showHat = true;
		state.id = dev.zenith.feature.HeadPets.PREVIEW_ID;
		state.boundingBoxWidth = 0.6f;
		state.boundingBoxHeight = 1.8f;
		state.bodyRot = 180;
		state.yRot = 0;
		state.ageInTicks = time * 20;
		float scale = tall / state.boundingBoxHeight * 1.9f * zoom;
		Quaternionf camera = new Quaternionf().rotateX((float) Math.toRadians(-12));
		Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI).mul(camera).rotateY((float) Math.toRadians(180 - turn));
		int half = Math.round(tall * 1.3f);
		g.entity(state, scale, new Vector3f(0, 1.65f, 0), rotation, camera, cx - half, cy - half, cx + half, cy + half);
	}
}
