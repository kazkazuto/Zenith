package dev.zenith.mixin;

import dev.zenith.core.GroundLoot;
import dev.zenith.feature.HideSpawnPlayers;
import dev.zenith.feature.ScytheEffects;
import dev.zenith.feature.scene.DropScenes;
import dev.zenith.feature.scene.Gamble;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({EntityRenderDispatcher.class})
abstract class HiddenEntityMixin {
   @Inject(
      method = {"shouldRender"},
      at = {@At("HEAD")},
      cancellable = true,
      require = 0
   )
   private <E extends Entity> void zenith$hidden(E entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
      if (HideSpawnPlayers.hidden(entity) || ScytheEffects.entityHidden(entity) || GroundLoot.unread(entity) || DropScenes.hides(entity.getId()) || Gamble.hides(entity.getId()) || dev.zenith.feature.starfall.Starfall.hides(entity)) {
         cir.setReturnValue(false);
      }
   }
}
