package dev.zenith.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Which entities glow, and the window title. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
	private void zenith$glow(Entity entity, CallbackInfoReturnable<Boolean> cir) {
		// Room Glow: in a dungeon, only the mobs in your room (or just the starred ones) glow.
		Boolean room = dev.zenith.feature.dungeon.RoomGlow.glows(entity);
		if (room != null) cir.setReturnValue(room);
	}

	/** The finished frame, HUD and menus included, just before it goes to the window. */
	@Inject(method = "renderFrame", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;blitToScreen()V"), require = 0)
	private void zenith$frame(boolean advance, CallbackInfo ci) {
		dev.zenith.feature.clip.FrameTap.frame(((Minecraft) (Object) this).getMainRenderTarget());
	}

	/** The window title shown as just "Minecraft", the name Discord looks for. */
	@Inject(method = "createTitle", at = @At("RETURN"), cancellable = true)
	private void zenith$title(CallbackInfoReturnable<String> cir) {
		if (dev.zenith.Config.get().plainWindowTitle) cir.setReturnValue("Minecraft");
	}
}
