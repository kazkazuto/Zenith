package dev.zenith.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Where a container window sits on screen, to find a slot's position for Fire Sale's cursor placement. */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccess {
	@Accessor("leftPos")
	int zenith$leftPos();

	@Accessor("topPos")
	int zenith$topPos();

	@Accessor("hoveredSlot")
	net.minecraft.world.inventory.Slot zenith$hoveredSlot();
}
