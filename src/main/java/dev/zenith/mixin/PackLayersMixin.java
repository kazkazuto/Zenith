package dev.zenith.mixin;

import dev.zenith.feature.pack.PackLayers;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.PackRepository;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** Puts Zenith's layers over the resource packs as they load. Data packs use the same class, and are left alone. */
@Mixin(PackRepository.class)
public class PackLayersMixin {
	@Inject(method = "openAllSelected", at = @At("RETURN"), cancellable = true, require = 0)
	private void zenith$layers(CallbackInfoReturnable<List<PackResources>> cir) {
		Minecraft mc = Minecraft.getInstance();
		if (mc != null && mc.getResourcePackRepository() == (Object) this) cir.setReturnValue(PackLayers.over(cir.getReturnValue()));
	}
}
