package dev.zenith.mixin;

import dev.zenith.feature.DropAlerts;
import dev.zenith.feature.PopupEditor;
import net.minecraft.client.gui.Gui;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Titles and the action bar are where the server's drop pop-up writes its words, which Drop Alerts can hide. */
@Mixin(Gui.class)
abstract class GuiMixin implements PopupEditor.Source {
	@Shadow private Component title;
	@Shadow private Component subtitle;
	@Shadow private int titleTime;
	@Shadow private int titleFadeInTime;
	@Shadow private int titleStayTime;
	@Shadow private int titleFadeOutTime;

	@Override
	public PopupEditor.Title zenith$popup() {
		if (titleTime <= 0 || title == null) return null;
		return new PopupEditor.Title(title, subtitle, titleTime, titleFadeInTime + titleStayTime + titleFadeOutTime);
	}

	// Check the assembled pair, regardless of which packet arrived first. Run before RGB title styling.
	@Inject(method = "extractTitle", at = @At("HEAD"), require = 0, cancellable = true, order = 900)
	private void zenith$popupStyle(CallbackInfo ci) {
		if (PopupEditor.replaces(zenith$popup())) ci.cancel();
	}

	@Inject(method = "setOverlayMessage", at = @At("HEAD"), cancellable = true)
	private void zenith$actionBar(Component message, boolean tinted, CallbackInfo ci) {
		if (DropAlerts.textPopUp(message, () -> ((Gui)(Object)this).setOverlayMessage(message, tinted))) ci.cancel();
	}

	/** The health and mana bars read their numbers here, and take them off the line. */
	@ModifyVariable(method = "setOverlayMessage", at = @At("HEAD"), argsOnly = true)
	private Component zenith$statBars(Component message) {
		return dev.zenith.feature.StatBars.actionBar(message);
	}

	@Inject(method = "setTitle", at = @At("HEAD"), cancellable = true)
	private void zenith$title(Component title, CallbackInfo ci) {
		if (DropAlerts.textPopUp(title, () -> ((Gui)(Object)this).setTitle(title))) ci.cancel();
	}

	@Inject(method = "setSubtitle", at = @At("HEAD"), cancellable = true)
	private void zenith$subtitle(Component subtitle, CallbackInfo ci) {
		if (DropAlerts.textPopUp(subtitle, () -> ((Gui)(Object)this).setSubtitle(subtitle))) ci.cancel();
	}
}
