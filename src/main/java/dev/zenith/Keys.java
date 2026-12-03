package dev.zenith;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/** Reads keys straight off the keyboard and mouse, past anything that holds a KeyMapping up. */
public final class Keys {
	private Keys() {
	}

	/** Whether the key or mouse button bound to {@code mapping} is physically held right now. */
	public static boolean held(KeyMapping mapping) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.getWindow() == null || mapping.isUnbound()) return false;
		InputConstants.Key key = KeyMappingHelper.getBoundKeyOf(mapping);
		return switch (key.getType()) {
			case MOUSE -> GLFW.glfwGetMouseButton(mc.getWindow().handle(), key.getValue()) == GLFW.GLFW_PRESS;
			case KEYSYM -> InputConstants.isKeyDown(mc.getWindow(), key.getValue());
			default -> false;
		};
	}

	/** Binds {@code mapping} to {@code key} (UNKNOWN clears it), saved in Minecraft's options like a Controls change. */
	public static void bind(KeyMapping mapping, InputConstants.Key key) {
		mapping.setKey(key);
		KeyMapping.resetMapping();
		Minecraft.getInstance().options.save();
	}

	/** Whether {@code mapping} is bound to a mouse button. */
	public static boolean isMouse(KeyMapping mapping) {
		return !mapping.isUnbound() && KeyMappingHelper.getBoundKeyOf(mapping).getType() == InputConstants.Type.MOUSE;
	}

	/** The bound key's name for display, e.g. "F4" or "Not set". */
	public static String name(KeyMapping mapping) {
		return mapping.isUnbound() ? "Not set" : mapping.getTranslatedKeyMessage().getString();
	}
}
