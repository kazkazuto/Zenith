package dev.zenith.mixin;

import dev.zenith.feature.TopBar;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.network.chat.Component;
import net.minecraft.world.BossEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Dragon boss bars and their names in the dragon's own color. */
@Mixin(BossHealthOverlay.class)
abstract class DragonBarMixin {
	@ModifyArg(method = "extractRenderState", at = @At(value = "INVOKE", target =
			"Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"), index = 1, require = 0)
	private Component zenith$dragonName(Component name) {
		return TopBar.dragonName(name);
	}

	@Inject(method = "extractBar(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IILnet/minecraft/world/BossEvent;)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void zenith$dragonBar(GuiGraphicsExtractor g, int x, int y, BossEvent event, CallbackInfo ci) {
		if (TopBar.drawDragonBar(g, x, y, event)) ci.cancel();
	}
}
