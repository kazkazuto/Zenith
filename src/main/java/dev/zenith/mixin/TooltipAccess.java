package dev.zenith.mixin;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

/** Item Design: hands its own tooltip parts to the game. */
@Mixin(GuiGraphicsExtractor.class)
public interface TooltipAccess {
	@Invoker("setTooltipForNextFrameInternal")
	void zenith$tooltipNext(Font font, List<ClientTooltipComponent> parts, int x, int y, ClientTooltipPositioner positioner, Identifier style, boolean replace);
}
