package dev.zenith.feature;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Hud;
import dev.zenith.ui.HudStyle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;

/** A feature whose HUD is a title over a few label and value lines, moved in the HUD editor. */
public abstract class Panel extends Feature implements Hud.Element {
	public record Row(String label, String value, int color) {
	}

	private final float x, y;

	protected Panel(String id, String name, String description, Category category, boolean on, float x, float y) {
		super(id, name, description, category, on);
		this.x = x;
		this.y = y;
	}

	/** What the panel shows now; empty keeps it off the screen. {@code sample} is the HUD editor's example. */
	protected abstract List<Row> rows(boolean sample);

	@Override
	public void init() {
		Hud.register(this);
	}

	@Override
	public String id() {
		return id;
	}

	@Override
	public String name() {
		return name;
	}

	@Override
	public float defaultX() {
		return x;
	}

	@Override
	public float defaultY() {
		return y;
	}

	private List<Row> cached = List.of();
	private long cachedAt;

	private List<Row> current(boolean sample) {
		if (!sample) {
			if (!enabled() || Minecraft.getInstance().player == null) return List.of();
			// Measuring and drawing ask several times a frame, and working the rows out can mean pricing every drop.
			long now = System.nanoTime();
			if (cachedAt == 0 || now - cachedAt > 50_000_000L) {
				cached = rows(false);
				cachedAt = now;
			}
			return cached;
		}
		List<Row> live = rows(false);
		return live.isEmpty() ? rows(true) : live;
	}

	/** Whether the panel's name is written over its rows now. */
	protected boolean titled(boolean sample) {
		return true;
	}

	@Override
	public int[] size(boolean sample) {
		List<Row> rows = current(sample);
		if (rows.isEmpty()) return null;
		Font font = Minecraft.getInstance().font;
		boolean titled = titled(sample);
		int w = titled ? font.width(name) + 16 : 0;
		for (Row r : rows) w = Math.max(w, font.width(r.label()) + font.width(r.value()) + 24);
		return new int[]{w, (titled ? 17 : 6) + rows.size() * 10};
	}

	@Override
	public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
		List<Row> rows = current(sample);
		int[] size = size(sample);
		if (size == null) return;
		Font font = Minecraft.getInstance().font;
		HudStyle.panel(g, x, y, size[0], size[1]);
		boolean titled = titled(sample);
		if (titled) Draw.text(g, font, name, x + 7, y + 4, HudStyle.accent(x, y));
		int at = y + (titled ? 15 : 4);
		for (Row r : rows) {
			Draw.text(g, font, r.label(), x + 7, at, 0xFFC9C9D4);
			Draw.text(g, font, r.value(), x + size[0] - 7 - font.width(r.value()), at, r.color());
			at += 10;
		}
	}

	/** "1m05s", "9s". */
	public static String time(long ms) {
		long s = Math.max(0, (ms + 999) / 1000);
		return s < 60 ? s + "s" : s / 60 + "m" + (s % 60 < 10 ? "0" : "") + s % 60 + "s";
	}
}
