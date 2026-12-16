package dev.zenith;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

import java.util.HashSet;
import java.util.Set;

/**
 * Reads keys straight off the keyboard and mouse, past anything that holds a KeyMapping up.
 *
 * A bind is one number: the key (or a mouse button, as {@link #MOUSE_BASE} plus its number), and above the low 16 bits
 * the modifiers held with it, as GLFW's own flags. So Alt+W is one number, and a plain key is the number it always was.
 */
public final class Keys {
	private Keys() {
	}

	/** Keys the mod saves as a number: a mouse button is stored as this plus its number, so every bind holds either. */
	public static final int MOUSE_BASE = 1000;

	private static final int KEY = 0xFFFF;

	/** Keys that have a combo somewhere: while Ctrl, Alt or Win is down, their plain bind stands aside. */
	private static final Set<Integer> COMBINED = new HashSet<>();

	/** A bind from a key (or mouse) code and the modifiers of the event that set it. */
	public static int combo(int code, int modifiers) {
		int mods = modifiers & (GLFW.GLFW_MOD_SHIFT | GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_ALT | GLFW.GLFW_MOD_SUPER);
		return code | mods << 16;
	}

	/** Whether a key is Shift, Ctrl, Alt or Win: waited on, since another key may follow it. */
	public static boolean isModifier(int key) {
		return key >= GLFW.GLFW_KEY_LEFT_SHIFT && key <= GLFW.GLFW_KEY_RIGHT_SUPER;
	}

	/** Whether the saved key (or mouse button) is physically held right now, with its modifiers. */
	public static boolean down(int saved) {
		Minecraft mc = Minecraft.getInstance();
		if (saved < 0 || mc.getWindow() == null) return false;
		int code = saved & KEY, mods = saved >>> 16;
		if (mods != 0) COMBINED.add(code);
		if (!raw(mc, code)) return false;
		if (mods != 0) return modsHeld(mods);
		return !COMBINED.contains(code) || !(any(mc, GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_KEY_RIGHT_CONTROL)
				|| any(mc, GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_RIGHT_ALT) || any(mc, GLFW.GLFW_KEY_LEFT_SUPER, GLFW.GLFW_KEY_RIGHT_SUPER));
	}

	private static boolean raw(Minecraft mc, int code) {
		if (code >= MOUSE_BASE) return GLFW.glfwGetMouseButton(mc.getWindow().handle(), code - MOUSE_BASE) == GLFW.GLFW_PRESS;
		return InputConstants.isKeyDown(mc.getWindow(), code);
	}

	private static boolean any(Minecraft mc, int left, int right) {
		return InputConstants.isKeyDown(mc.getWindow(), left) || InputConstants.isKeyDown(mc.getWindow(), right);
	}

	private static boolean modsHeld(int mods) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.getWindow() == null) return false;
		return ((mods & GLFW.GLFW_MOD_SHIFT) == 0 || any(mc, GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT))
				&& ((mods & GLFW.GLFW_MOD_CONTROL) == 0 || any(mc, GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_KEY_RIGHT_CONTROL))
				&& ((mods & GLFW.GLFW_MOD_ALT) == 0 || any(mc, GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_RIGHT_ALT))
				&& ((mods & GLFW.GLFW_MOD_SUPER) == 0 || any(mc, GLFW.GLFW_KEY_LEFT_SUPER, GLFW.GLFW_KEY_RIGHT_SUPER));
	}

	private static String prefix(int mods) {
		return ((mods & GLFW.GLFW_MOD_CONTROL) != 0 ? "Ctrl + " : "") + ((mods & GLFW.GLFW_MOD_SHIFT) != 0 ? "Shift + " : "")
				+ ((mods & GLFW.GLFW_MOD_ALT) != 0 ? "Alt + " : "") + ((mods & GLFW.GLFW_MOD_SUPER) != 0 ? "Win + " : "");
	}

	/** A saved key's name for display: "F4", "Mouse 4", "Alt + W". */
	public static String savedName(int saved) {
		int code = saved & KEY;
		String name;
		if (code >= MOUSE_BASE) {
			int b = code - MOUSE_BASE;
			name = b == 0 ? "Left Button" : b == 1 ? "Right Button" : b == 2 ? "Middle Button" : "Mouse " + (b + 1);
		} else name = InputConstants.Type.KEYSYM.getOrCreate(code).getDisplayName().getString();
		return prefix(saved >>> 16) + name;
	}

	/** The modifiers a KeyMapping wants with its key. Saved with the key, so a change in Controls drops them. */
	private static int mods(KeyMapping mapping) {
		Config c = Config.get();
		if (c.keyCombos.isEmpty()) return 0;
		Integer saved = c.keyCombos.get(mapping.getName());
		if (saved == null || mapping.isUnbound()) return 0;
		InputConstants.Key key = KeyMappingHelper.getBoundKeyOf(mapping);
		int code = key.getType() == InputConstants.Type.MOUSE ? MOUSE_BASE + key.getValue() : key.getValue();
		return (saved & KEY) == code ? saved >>> 16 : 0;
	}

	/** Whether {@code mapping}'s modifiers, if it has any, are held. */
	public static boolean allows(KeyMapping mapping) {
		int mods = mods(mapping);
		return mods == 0 || modsHeld(mods);
	}

	/** Whether the key or mouse button bound to {@code mapping} is physically held right now. */
	public static boolean held(KeyMapping mapping) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.getWindow() == null || mapping.isUnbound() || !allows(mapping)) return false;
		InputConstants.Key key = KeyMappingHelper.getBoundKeyOf(mapping);
		return switch (key.getType()) {
			case MOUSE -> GLFW.glfwGetMouseButton(mc.getWindow().handle(), key.getValue()) == GLFW.GLFW_PRESS;
			case KEYSYM -> InputConstants.isKeyDown(mc.getWindow(), key.getValue());
			default -> false;
		};
	}

	/** Binds {@code mapping} to {@code key} (UNKNOWN clears it), saved in Minecraft's options like a Controls change. */
	public static void bind(KeyMapping mapping, InputConstants.Key key) {
		bind(mapping, key, 0);
	}

	/** The same, with the modifiers to hold with it. */
	public static void bind(KeyMapping mapping, InputConstants.Key key, int modifiers) {
		mapping.setKey(key);
		KeyMapping.resetMapping();
		int code = key.getType() == InputConstants.Type.MOUSE ? MOUSE_BASE + key.getValue() : key.getValue();
		int saved = combo(code, modifiers);
		if (key != InputConstants.UNKNOWN && saved >>> 16 != 0) Config.get().keyCombos.put(mapping.getName(), saved);
		else Config.get().keyCombos.remove(mapping.getName());
		Config.save();
		Minecraft.getInstance().options.save();
	}

	/** Whether {@code mapping} is bound to a mouse button. */
	public static boolean isMouse(KeyMapping mapping) {
		return !mapping.isUnbound() && KeyMappingHelper.getBoundKeyOf(mapping).getType() == InputConstants.Type.MOUSE;
	}

	/** The bound key's name for display, e.g. "F4", "Alt + W" or "Not set". */
	public static String name(KeyMapping mapping) {
		return mapping.isUnbound() ? "Not set" : prefix(mods(mapping)) + mapping.getTranslatedKeyMessage().getString();
	}
}
