package dev.zenith.feature.scene;

import com.mojang.blaze3d.platform.Lighting.Entry;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.AbstractSkullBlock;

final class SceneItem {
   private static final float HEAD_TURN = (float) Math.PI;

   private SceneItem() {
   }

   static void draw(GuiGraphicsExtractor g, ItemStack stack, float cx, float cy, float size, float yaw, float pitch, float roll) {
      Minecraft mc = Minecraft.getInstance();
      if (stack.getItem() instanceof BlockItem block && block.getBlock() instanceof AbstractSkullBlock) {
         yaw += (float) Math.PI;
      }

      ItemStackRenderState model = new ItemStackRenderState();
      mc.getItemModelResolver().updateForTopItem(model, stack, ItemDisplayContext.FIXED, mc.level, mc.player, 0);
      int half = Math.round(size * 1.2F);
      if (half >= 1) {
         int x0 = Math.round(cx) - half;
         int y0 = Math.round(cy) - half;
         int x1 = Math.round(cx) + half;
         int y1 = Math.round(cy) + half;
         g.guiRenderState
            .addPicturesInPictureState(
               new SceneItem.State(model, yaw, pitch, roll, x0, y0, x1, y1, size * 2.0F, PictureInPictureRenderState.getBounds(x0, y0, x1, y1, null))
            );
      }
   }

   static final class Renderer extends PictureInPictureRenderer<SceneItem.State> {
      Renderer(BufferSource buffers) {
         super(buffers);
      }

      public Class<SceneItem.State> getRenderStateClass() {
         return SceneItem.State.class;
      }

      protected void renderToTexture(SceneItem.State state, PoseStack pose) {
         pose.scale(1.0F, -1.0F, -1.0F);
         pose.mulPose(Axis.YP.rotation(state.yaw()));
         pose.mulPose(Axis.XP.rotation(state.pitch()));
         pose.mulPose(Axis.ZP.rotation(state.roll()));
         Minecraft mc = Minecraft.getInstance();
         mc.gameRenderer.getLighting().setupFor(Entry.ITEMS_3D);
         FeatureRenderDispatcher features = mc.gameRenderer.getFeatureRenderDispatcher();
         state.item().submit(pose, features.getSubmitNodeStorage(), 15728880, OverlayTexture.NO_OVERLAY, 0);
         features.renderAllFeatures();
      }

      protected float getTranslateY(int height, int guiScale) {
         return height / 2.0F;
      }

      protected String getTextureLabel() {
         return "zenith_scene_item";
      }
   }

   record State(ItemStackRenderState item, float yaw, float pitch, float roll, int x0, int y0, int x1, int y1, float scale, ScreenRectangle bounds)
      implements PictureInPictureRenderState {
      public ScreenRectangle scissorArea() {
         return null;
      }
   }
}
