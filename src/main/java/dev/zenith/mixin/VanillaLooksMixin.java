package dev.zenith.mixin;

import dev.zenith.feature.custom.VanillaLooks;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.ArrayList;
import java.util.List;

/** Adds Zenith's copies of the default weapons and tools to every resource load. */
@Mixin(ReloadableResourceManager.class)
abstract class VanillaLooksMixin {
	@ModifyVariable(method = "createReload", at = @At("HEAD"), argsOnly = true, require = 0)
	private List<PackResources> zenith$defaultLooks(List<PackResources> packs) {
		List<PackResources> all = new ArrayList<>(packs);
		all.add(new VanillaLooks(packs));
		return all;
	}
}
