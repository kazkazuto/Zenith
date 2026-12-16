package dev.zenith.ui;

import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.feature.fx.Effects;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import java.util.List;

/** Picking particle cosmetics: one for your head, one for your back and one around you, with a live preview. */
public final class ParticlesScreen extends PickerScreen {
	private Effects.Slot slot = Effects.Slot.HEAD;
	private EditBox first, second;

	public ParticlesScreen(Screen parent) {
		super(Component.literal("Particle cosmetics"), parent);
	}

	private Config.Fx fx() {
		return Config.get().fx(slot);
	}

	@Override
	protected void init() {
		int x = left() + W - 120;
		first = hexBox(x, top() + 68, fx().color, rgb -> fx().color = rgb);
		second = hexBox(x, top() + 126, fx().color2, rgb -> fx().color2 = rgb);
	}

	private void show(Effects.Slot next) {
		slot = next;
		sync();
	}

	private void sync() {
		int a = fx().color, b = fx().color2;
		first.setValue(hex(a));
		second.setValue(hex(b));
	}

	private void wear(Effects.Style style) {
		Config.Fx fx = fx();
		if (style == null) {
			fx.style = "";
		} else {
			fx.style = style.id();
			// Each effect arrives in its own colors, ready to change.
			fx.color = style.color();
			fx.color2 = style.color2();
		}
		sync();
		Config.save();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		panel(g);
		int x = left(), y = top();
		int tx = x + 10;
		for (Effects.Slot s : Effects.Slot.values()) {
			button(g, tx, y + 26, 34, s.label, s == slot, mouseX, mouseY, () -> show(s));
			tx += 37;
		}
		Config.Fx fx = fx();
		int row = y + 46;
		button(g, x + 10, row, 108, "None", fx.style.isEmpty(), mouseX, mouseY, () -> wear(null));
		int i = 0;
		for (Effects.Style style : Effects.ALL) {
			if (style.slot() != slot) continue;
			row += 17;
			// Two columns once a list is long enough to need it.
			button(g, x + 10, row, 108, style.name(), fx.style.equals(style.id()), mouseX, mouseY, () -> wear(style));
			i++;
		}

		int px = x + 126, pw = 138;
		Draw.round(g, px, y + 26, pw, H - 36, 6, Theme.CARD);
		preview(g, px + pw / 2, y + 26 + H - 36 - 34);

		int cx = x + W - 120;
		Draw.text(g, font, "First color", cx, y + 28, Theme.MUTED);
		swatches(g, cx, y + 39, fx.color, mouseX, mouseY, rgb -> {
			fx().color = rgb;
			sync();
		});
		Draw.text(g, font, "Second color", cx, y + 86, Theme.MUTED);
		swatches(g, cx, y + 97, fx.color2, mouseX, mouseY, rgb -> {
			fx().color2 = rgb;
			sync();
		});
		button(g, cx, y + 148, 110, "Rainbow: " + (fx.rainbow ? "on" : "off"), fx.rainbow, mouseX, mouseY, () -> fx().rainbow = !fx().rainbow);
		Draw.textCentered(g, font, "Size " + fx.size + "%", cx + 55, y + 172, Theme.TEXT);
		button(g, cx, y + 168, 20, "-", false, mouseX, mouseY, () -> fx().size = Math.max(50, fx().size - 10));
		button(g, cx + 90, y + 168, 20, "+", false, mouseX, mouseY, () -> fx().size = Math.min(200, fx().size + 10));
		boolean others = Config.get().fxOthers;
		button(g, cx, y + 190, 110, "See others': " + (others ? "on" : "off"), others, mouseX, mouseY, () -> Config.get().fxOthers = !Config.get().fxOthers);
		button(g, cx, y + H - 26, 110, "Done", false, mouseX, mouseY, this::onClose);
		super.extractRenderState(g, mouseX, mouseY, partialTick);
	}

	/** A figure turning slowly (from behind for back pieces), with everything you're wearing around it. */
	private void preview(GuiGraphicsExtractor g, int cx, int feet) {
		double t = Util.getMillis() / 1000.0, scale = 46;
		double turn = slot == Effects.Slot.BACK ? Math.PI + Math.sin(t * 0.7) * 0.6 : t * 0.5;
		g.enableScissor(left() + 126, top() + 26, left() + 264, top() + H - 10);
		motes(g, cx, feet, t, turn, scale, false);
		// The figure: head, body, arms and legs, flat.
		int s = (int) (scale * 0.0625), body = Theme.FIELD_HOVER, limb = Theme.FIELD;
		int head = feet - (int) (2.0 * scale);
		Draw.round(g, cx - 4 * s, head, 8 * s, 8 * s, 3, body);
		Draw.rect(g, cx - 4 * s, head + 8 * s, 8 * s, 12 * s, body);
		Draw.rect(g, cx - 8 * s, head + 8 * s, 4 * s, 12 * s, limb);
		Draw.rect(g, cx + 4 * s, head + 8 * s, 4 * s, 12 * s, limb);
		Draw.rect(g, cx - 4 * s, head + 20 * s, 4 * s, 12 * s, limb);
		Draw.rect(g, cx, head + 20 * s, 4 * s, 12 * s, body);
		motes(g, cx, feet, t, turn, scale, true);
		g.disableScissor();
	}

	private void motes(GuiGraphicsExtractor g, int cx, int feet, double t, double turn, double scale, boolean front) {
		double cos = Math.cos(turn), sin = Math.sin(turn);
		Effects.Mote m = new Effects.Mote();
		for (Effects.Slot s : List.of(Effects.Slot.HEAD, Effects.Slot.BACK, Effects.Slot.AURA)) {
			Config.Fx fx = Config.get().fx(s);
			Effects.Style style = Effects.byId(s, fx.style);
			if (style == null) continue;
			for (int i = 0; i < style.count(); i++) {
				Effects.place(style, i, t, 1.62, m);
				double depth = m.ahead * cos + m.right * sin;
				if (depth >= 0 != front) continue;
				// Facing you, their right hand is on your left.
				double sx = -m.right * cos + m.ahead * sin;
				int size = Math.max(2, (int) Math.round(m.size * scale * 1.2 * fx.size / 100.0));
				int rgb = Effects.color(fx.color, fx.color2, fx.rainbow, m, i, style.count(), t);
				double dx = -m.dirRight * cos + m.dirAhead * sin;
				g.pose().pushMatrix();
				g.pose().translate((float) (cx + sx * scale), (float) (feet - m.up * scale));
				if (dx != 0 || m.dirUp != 0) g.pose().rotate((float) Math.atan2(dx, m.dirUp));
				g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(Zenith.ID, "textures/particle/" + m.sprite.file() + ".png"),
						-size / 2, -size / 2, 0f, 0f, size, size, 32, 32, 32, 32, ((int) (m.alpha * 255) << 24) | rgb);
				g.pose().popMatrix();
			}
		}
	}
}
