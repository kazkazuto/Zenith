package dev.zenith.mixin;

import dev.zenith.feature.RgbEverything;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** RGB Everything: says which part of the screen is being drawn. */
@Mixin(Gui.class)
abstract class RgbGuiMixin {
	@Inject(method = "extractScoreboardSidebar", at = @At("HEAD"), require = 0)
	private void zenith$scoreboardIn(CallbackInfo ci) {
		RgbEverything.area = RgbEverything.Area.SCOREBOARD;
	}

	@Inject(method = "extractScoreboardSidebar", at = @At("RETURN"), require = 0)
	private void zenith$scoreboardOut(CallbackInfo ci) {
		RgbEverything.area = null;
	}

	@Inject(method = "extractTabList", at = @At("HEAD"), require = 0)
	private void zenith$tabIn(CallbackInfo ci) {
		RgbEverything.area = RgbEverything.Area.TAB;
	}

	@Inject(method = "extractTabList", at = @At("RETURN"), require = 0)
	private void zenith$tabOut(CallbackInfo ci) {
		RgbEverything.area = null;
	}

	@Inject(method = "extractBossOverlay", at = @At("HEAD"), require = 0)
	private void zenith$bossIn(CallbackInfo ci) {
		RgbEverything.area = RgbEverything.Area.TITLES;
	}

	@Inject(method = "extractBossOverlay", at = @At("RETURN"), require = 0)
	private void zenith$bossOut(CallbackInfo ci) {
		RgbEverything.area = null;
	}

	@Inject(method = "extractTitle", at = @At("HEAD"), require = 0)
	private void zenith$titleIn(CallbackInfo ci) {
		RgbEverything.area = RgbEverything.Area.TITLES;
	}

	@Inject(method = "extractTitle", at = @At("RETURN"), require = 0)
	private void zenith$titleOut(CallbackInfo ci) {
		RgbEverything.area = null;
	}

	@Inject(method = "extractOverlayMessage", at = @At("HEAD"), require = 0)
	private void zenith$overlayIn(CallbackInfo ci) {
		RgbEverything.area = RgbEverything.Area.TITLES;
	}

	@Inject(method = "extractOverlayMessage", at = @At("RETURN"), require = 0)
	private void zenith$overlayOut(CallbackInfo ci) {
		RgbEverything.area = null;
	}
}
