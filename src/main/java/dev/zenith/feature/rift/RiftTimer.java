package dev.zenith.feature.rift;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.setting.BoolSetting;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Hud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The rift's time left as a panel you can put anywhere, colored as its boss bar is. */
public final class RiftTimer extends Feature implements Hud.Element {
	private static RiftTimer instance;

	private final BoolSetting hideBar = add(new BoolSetting("hideBar", "Hide the boss bar", "The timer takes the rift boss bar's place.", true));

	public RiftTimer() {
		super("riftTimer", "Rift Timer", "Your time left in the rift, on a panel you can move in the HUD editor.", Category.RIFT, true);
		instance = this;
	}

	static boolean replacesBar() {
		return instance != null && instance.enabled() && instance.hideBar.on();
	}

	@Override
	public void init() {
		Hud.register(this);
	}

	@Override
	public String id() {
		return "rifttimer";
	}

	@Override
	public String name() {
		return "Rift timer";
	}

	@Override
	public float defaultX() {
		return .5f;
	}

	@Override
	public float defaultY() {
		return .02f;
	}

	@Override
	public int[] size(boolean sample) {
		if (!sample && (!enabled() || Rift.clock() == null)) return null;
		return new int[]{104, 33};
	}

	@Override
	public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
		Rift.Clock c = Rift.clock();
		if (c == null) {
			if (!sample) return;
			c = new Rift.Clock(39 * 60 + 53, .95f, net.minecraft.world.BossEvent.BossBarColor.PURPLE, false);
		}
		int color = switch (c.color()) {
			case PINK -> 0xFFFF6EC7;
			case BLUE -> 0xFF3FB8FF;
			case RED -> 0xFFFF4D4D;
			case GREEN -> 0xFF5CE65C;
			case YELLOW -> 0xFFFFD84D;
			case PURPLE -> 0xFFB15CFF;
			case WHITE -> 0xFFF2F2F2;
		};
		Font font = Minecraft.getInstance().font;
		dev.zenith.ui.HudStyle.panel(g, x, y, 104, 33);
		String label = c.getOut() ? "GET OUT" : "THE RIFT";
		Draw.text(g, font, label, x + 52 - font.width(label) / 2, y + 4, color);
		String time = String.format(java.util.Locale.ROOT, "%d:%02d", c.seconds() / 60, c.seconds() % 60);
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x + 52, y + 14);
		pose.scale(1.5f, 1.5f);
		Draw.text(g, font, time, -font.width(time) / 2, 0, 0xFFFFFFFF);
		pose.popMatrix();
		Draw.rect(g, x + 7, y + 28, 90, 2, 0x50FFFFFF);
		Draw.rect(g, x + 7, y + 28, Math.round(90 * Math.clamp(c.progress(), 0f, 1f)), 2, color);
	}
}
