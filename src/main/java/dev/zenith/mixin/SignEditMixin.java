package dev.zenith.mixin;

import dev.zenith.feature.SignKeys;
import dev.zenith.feature.auction.AuctionSearch;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Enter (and the number pad's) closes a sign the way the Done button does. */
@Mixin(AbstractSignEditScreen.class)
public abstract class SignEditMixin implements dev.zenith.core.SignTyping {
	@Shadow
	private net.minecraft.client.gui.font.TextFieldHelper signField;

	@Shadow
	private void setMessage(String message) {
	}

	@Override
	public void zenith$type(String text) {
		setMessage(text);
		if (signField != null) signField.setCursorToEnd();
	}

	@Shadow
	@Final
	protected SignBlockEntity sign;
	@Shadow
	@Final
	private String[] messages;

	@Inject(method = "removed", at = @At("HEAD"), require = 0)
	private void zenith$rememberSearch(CallbackInfo ci) {
		AuctionSearch.signClosed(sign, messages[0]);
	}

	@Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true, require = 0)
	private void zenith$enterIsDone(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
		if (!SignKeys.on() || AuctionSearch.leaveAlone(sign) || event.key() != 257 && event.key() != 335) return;
		((AbstractSignEditScreen) (Object) this).onClose();
		cir.setReturnValue(true);
	}
}
