package dev.zenith.feature.world;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.IntSetting;

/** How the third-person camera behaves: no front view, through walls, and further back. */
public final class CameraOptions extends Feature {
	private static CameraOptions instance;

	private final BoolSetting noFront = add(new BoolSetting("noFront", "No front view", "The perspective key only swaps between first and third person.", true));
	private final BoolSetting noclip = add(new BoolSetting("noclip", "Camera goes through walls", "In third person, walls no longer push the camera in.", false));
	private final IntSetting distance = add(new IntSetting("distance", "Camera distance", "How far back third person sits; the game's own is 4.", 4, 2, 40, " blocks"));

	public CameraOptions() {
		super("cameraOptions", "Camera", "No front view, a camera that goes through walls, and a longer third-person zoom.", Category.WORLD, false);
		instance = this;
	}

	@Override
	public void init() {
	}

	public static boolean skipsFront() {
		return instance != null && instance.enabled() && instance.noFront.on();
	}

	public static boolean through() {
		return instance != null && instance.enabled() && instance.noclip.on();
	}

	/** The distance to ask the game for, from the one it wanted (which counts your size). */
	public static float distance(float wanted) {
		return instance == null || !instance.enabled() ? wanted : wanted * instance.distance.get() / 4f;
	}
}
