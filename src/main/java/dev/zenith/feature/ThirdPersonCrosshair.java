package dev.zenith.feature;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ChoiceSetting;
import dev.zenith.setting.ColorSetting;
import dev.zenith.setting.IntSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** A crosshair in the middle of the screen while you're in F5 (third person), where the game draws none. */
public final class ThirdPersonCrosshair extends Feature {
	private static ThirdPersonCrosshair instance;

	private enum Style {MINECRAFT, THIN_CROSS, BOLD_CROSS, DOT, GAP_CROSS, RING, CUSTOM}

	private final ChoiceSetting<Style> style = add(new ChoiceSetting<>("style", "Style", "Minecraft's own crosshair, a few presets, or Custom to use the settings below.", Style.MINECRAFT));
	private final ColorSetting color = add(new ColorSetting("color", "Color", "The crosshair's color.", 0xFFFFFFFF));
	private final IntSetting size = add(new IntSetting("size", "Size", "How long each arm is.", 5, 2, 20, "px"));
	private final IntSetting gap = add(new IntSetting("gap", "Gap", "The empty space in the middle.", 2, 0, 10, "px"));
	private final IntSetting thickness = add(new IntSetting("thickness", "Thickness", "How thick the lines are.", 1, 1, 4, "px"));
	private final BoolSetting edge = add(new BoolSetting("edge", "Dark edge", "A thin dark border so it shows on any background.", true));
	private final BoolSetting back = add(new BoolSetting("back", "Show from behind", "Show the crosshair in the rear third-person view.", true));
	private final BoolSetting front = add(new BoolSetting("front", "Show when facing you", "Show the crosshair in the front-facing third-person view.", false));

	public ThirdPersonCrosshair() {
		super("thirdPersonCrosshair", "F5 Crosshair", "A crosshair in the middle of the screen in third person, where the game shows none.", Category.VISUAL, false);
		instance = this;
	}

	@Override
	public void init() {
	}

	public static void draw(GuiGraphicsExtractor g) {
		ThirdPersonCrosshair c = instance;
		Minecraft mc = Minecraft.getInstance();
		if (c == null || !c.enabled() || mc.player == null || mc.options.hideGui || mc.screen != null) return;
		var camera = mc.options.getCameraType();
		if (camera.isFirstPerson()) return;
		if (camera == net.minecraft.client.CameraType.THIRD_PERSON_FRONT ? !c.front.on() : !c.back.on()) return;
		int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
		Style st = c.style.get();
		if (st == Style.MINECRAFT) {
			g.blitSprite(net.minecraft.client.renderer.RenderPipelines.CROSSHAIR, net.minecraft.resources.Identifier.withDefaultNamespace("hud/crosshair"), cx - 7, cy - 7, 15, 15);
			return;
		}
		int arm = c.size.get(), gap = c.gap.get(), t = c.thickness.get(), fill = c.color.get();
		boolean edge = c.edge.on();
		switch (st) {
			case THIN_CROSS -> {
				arm = 5;
				gap = 2;
				t = 1;
				fill = 0xFFFFFFFF;
				edge = true;
			}
			case BOLD_CROSS -> {
				arm = 7;
				gap = 1;
				t = 3;
				fill = 0xFFFFFFFF;
				edge = true;
			}
			case GAP_CROSS -> {
				arm = 4;
				gap = 4;
				t = 1;
				fill = 0xFF55FFFF;
				edge = true;
			}
			case DOT -> {
				if (edge || true) g.fill(cx - 2, cy - 2, cx + 3, cy + 3, 0xFF000000);
				g.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xFFFFFFFF);
				return;
			}
			case RING -> {
				ring(g, cx, cy, 5, 0xFF000000, 2);
				ring(g, cx, cy, 5, 0xFFFFFFFF, 1);
				return;
			}
			default -> {
			}
		}
		int lo = -t / 2, hi = lo + t;
		// One bar for each side of the middle; the dark border goes down first, then the colour over it.
		int[][] bars = {{cx - gap - arm, cy + lo, cx - gap, cy + hi}, {cx + gap, cy + lo, cx + gap + arm, cy + hi},
				{cx + lo, cy - gap - arm, cx + hi, cy - gap}, {cx + lo, cy + gap, cx + hi, cy + gap + arm}};
		if (edge) for (int[] b : bars) g.fill(b[0] - 1, b[1] - 1, b[2] + 1, b[3] + 1, 0xFF000000);
		for (int[] b : bars) g.fill(b[0], b[1], b[2], b[3], fill);
	}

	/** A ring of squares, as wide as {@code half} is far from the middle; {@code size} is each square's side. */
	private static void ring(GuiGraphicsExtractor g, int cx, int cy, int half, int color, int size) {
		for (int i = 0; i < 24; i++) {
			double a = i * Math.PI / 12;
			int x = cx + (int) Math.round(Math.cos(a) * half), y = cy + (int) Math.round(Math.sin(a) * half);
			g.fill(x - size / 2, y - size / 2, x - size / 2 + size, y - size / 2 + size, color);
		}
	}
}
